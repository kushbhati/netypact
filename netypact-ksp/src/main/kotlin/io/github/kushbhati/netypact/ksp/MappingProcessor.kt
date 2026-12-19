package io.github.kushbhati.netypact.ksp

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.getDeclaredProperties
import com.google.devtools.ksp.isInternal
import com.google.devtools.ksp.isLocal
import com.google.devtools.ksp.isPrivate
import com.google.devtools.ksp.isProtected
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.FileLocation
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSNode
import com.google.devtools.ksp.symbol.KSPropertyDeclaration

class MappingProcessorProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        MappingProcessor(
            environment.codeGenerator,
            environment.logger,
            mountPackage = environment.options[MOUNT_PACKAGE_OPTION],
        )
}

/**
 * Reads every `@ApiMapping` property in a module and writes the mounting for
 * it: `mount(mapper)` for each `@ApiMapper` class or object, and
 * `mountDefault()` for the module's top-level mappings.
 *
 * A mapping's contract is its property's type, so the contract may come from
 * this module or from a dependency. Either way the processor that read its
 * `@ApiContract` wrote `<Name>Routable` beside it, which is all a mapping
 * mounts.
 */
class MappingProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
    private val mountPackage: String?,
) : SymbolProcessor {

    private var processed = false

    private var failed = false

    override fun process(resolver: Resolver): List<KSAnnotated> {
        // Mappings are written by hand, so the first round sees all of them.
        // Later rounds see only generated code, and must not write the
        // module's files a second time.
        if (processed) return emptyList()
        processed = true

        val mappers = resolver.getSymbolsWithAnnotation(MAPPER)
            .filterIsInstance<KSClassDeclaration>()
            .associateWith { mapperOf(it) }

        val mappings = resolver.getSymbolsWithAnnotation(MAPPING)
            .filterIsInstance<KSPropertyDeclaration>()
            .flatMap { ofProperty(it, mappers) }
            .sortedWith(SOURCE_ORDER)
            .toList()

        checkEachContractOnce(mappings)

        val top = mappings.filter { it.holder == null }
        val target = if (top.isEmpty()) null else target(top.first().at)

        // A rejected mapping writes nothing, so the error the processor gave is
        // the only one, not followed by the compiler's own about generated code.
        if (failed) return emptyList()

        mappings.filter { it.holder != null }
            .groupBy { it.holder!! }
            .forEach { (holder, held) -> writeMapper(holder, held) }

        if (target != null) writeDefault(target, top)

        return emptyList()
    }

    /**
     * The class or object a mapper is, checked once: generated code must be
     * able to name its type, and it must hold something to mount.
     */
    private fun mapperOf(declaration: KSClassDeclaration): Holder? {
        val name = declaration.nestedName()
        val chain = generateSequence<KSDeclaration>(declaration) { it.parentDeclaration }.toList()

        return when {
            declaration.classKind !in MAPPER_KINDS ->
                reject(declaration, "$name is marked @ApiMapper but is not a class or object")
            declaration.typeParameters.isNotEmpty() ->
                reject(declaration, "$name is generic; a mapper cannot say which $name to mount")
            chain.any { it.isPrivate() || it.isProtected() || it.isLocal() } ->
                reject(declaration, "$name is not visible to the generated code that mounts it")
            declaration.packageName.asString().isEmpty() ->
                reject(declaration, "$name is in the root package, which generated code cannot import")
            declaration.getDeclaredProperties().none { it.mapping() != null } ->
                reject(declaration, "$name is marked @ApiMapper but holds no @ApiMapping property")
            else -> Holder(
                type = declaration.qualifiedName!!.asString(),
                packageName = declaration.packageName.asString(),
                symbol = declaration.symbolName(),
                internal = chain.any { it.isInternal() },
            )
        }
    }

    private fun ofProperty(
        property: KSPropertyDeclaration,
        mappers: Map<KSClassDeclaration, Holder?>,
    ): List<Mapping> {
        val parent = property.parentDeclaration
        val simple = property.simpleName.asString()
        val name = when (parent) {
            is KSClassDeclaration -> "${parent.nestedName()}.$simple"
            else -> simple
        }

        when {
            property.isMutable -> return refuse(property, "$name is a var; a mapping is mounted once, so make it a val")
            property.isPrivate() || property.isProtected() || property.isLocal() ->
                return refuse(property, "$name is not visible to the generated code that mounts it")
            property.extensionReceiver != null ->
                return refuse(property, "$name is an extension; a mapping cannot say what to read it on")
            property.typeParameters.isNotEmpty() ->
                return refuse(property, "$name is generic; a mapping cannot say which $name to mount")
            parent != null && parent !is KSClassDeclaration ->
                return refuse(property, "$name is local to a function")
            parent == null && property.packageName.asString().isEmpty() ->
                return refuse(property, "$name is in the root package, which generated code cannot import")
        }

        // A mapping in a class or object belongs to it only when it is marked
        // @ApiMapper. A rejected mapper has already reported its error.
        val holder = (parent as? KSClassDeclaration)?.let { container ->
            if (container !in mappers) {
                return refuse(
                    property,
                    "$name is marked @ApiMapping inside ${container.nestedName()}, which is not @ApiMapper; " +
                        "mark ${container.nestedName()} @ApiMapper, or move $simple to the top level",
                )
            }
            mappers.getValue(container) ?: return emptyList()
        }

        val type = property.type.resolve()
        val declaration = type.declaration as? KSClassDeclaration
        val contracts = declaration
            ?.let { sequenceOf(it) + it.getAllSuperTypes().mapNotNull { s -> s.declaration as? KSClassDeclaration } }
            ?.filter { it.isContract() }
            ?.distinctBy { it.qualifiedName?.asString() }
            ?.toList()
            .orEmpty()

        when {
            contracts.isEmpty() -> return refuse(property, "$name is a ${type.source()}, which is not an @ApiContract")
            type.isMarkedNullable -> return refuse(property, "$name is nullable; a mapping must hold an implementation")
        }

        // An object or class is reached through the mapper; a top-level
        // property through its package.
        val reference = if (holder == null) "${property.packageName.asString()}.$simple" else null

        return contracts.map { contract ->
            Mapping(
                contract = contract.qualifiedName!!.asString(),
                routable = contract.routable(),
                holder = holder,
                api = { mapper -> reference ?: "$mapper.$simple" },
                at = property,
                sources = listOfNotNull(property.containingFile, contract.containingFile),
            )
        }
    }

    private fun checkEachContractOnce(mappings: List<Mapping>) {
        mappings.groupBy { it.contract }.values.filter { it.size > 1 }.forEach { repeated ->
            repeated.drop(1).forEach {
                report(it.at, "${it.contract} is mapped more than once; a server serves each contract at one place")
            }
        }
    }

    private fun target(at: KSNode): String? = when {
        mountPackage.isNullOrBlank() -> reject(
            at,
            "Top-level @ApiMapping needs the KSP option $MOUNT_PACKAGE_OPTION, the package to write mountDefault into: " +
                "ksp { arg(\"$MOUNT_PACKAGE_OPTION\", \"com.example.app\") }",
        )
        !PACKAGE_NAME.matches(mountPackage) -> reject(at, "$MOUNT_PACKAGE_OPTION '$mountPackage' is not a package name")
        else -> mountPackage
    }

    private fun writeMapper(holder: Holder, held: List<Mapping>) {
        codeGenerator.createNewFile(
            Dependencies(aggregating = false, *held.sources()),
            MOUNT_PACKAGE,
            holderFileName(holder),
        ).writer().use { out -> out.write(renderMapper(holder, held)) }
    }

    private fun writeDefault(target: String, top: List<Mapping>) {
        codeGenerator.createNewFile(
            Dependencies(aggregating = true, *top.sources()),
            target,
            DEFAULT_FILE,
        ).writer().use { out -> out.write(renderDefault(target, top)) }
    }

    private fun List<Mapping>.sources(): Array<KSFile> = flatMap { it.sources }.distinct().toTypedArray()

    private fun KSAnnotated.mapping(): KSAnnotation? = annotations.firstOrNull { it.isOf(MAPPING) }

    private fun KSClassDeclaration.isContract(): Boolean = annotations.any { it.isOf(CONTRACT) }

    private fun KSClassDeclaration.routable(): String =
        "${packageName.asString()}.${symbolName()}Routable"

    private fun <T> reject(at: KSNode, message: String): T? {
        report(at, message)
        return null
    }

    private fun refuse(at: KSNode, message: String): List<Mapping> {
        report(at, message)
        return emptyList()
    }

    private fun report(at: KSNode, message: String) {
        failed = true
        logger.error(message, at)
    }

    private companion object {
        const val PACKAGE = "io.github.kushbhati.netypact.api"

        const val MAPPING = "$PACKAGE.ApiMapping"

        const val MAPPER = "$PACKAGE.ApiMapper"

        const val CONTRACT = "$PACKAGE.ApiContract"

        /**
         * The order mappings are written in: as they appear in the source,
         * rather than in whatever order KSP finds them.
         */
        val SOURCE_ORDER = compareBy<Mapping>(
            { (it.at.location as? FileLocation)?.filePath },
            { (it.at.location as? FileLocation)?.lineNumber },
        )

        val MAPPER_KINDS = setOf(ClassKind.CLASS, ClassKind.OBJECT)

        val PACKAGE_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")
    }
}

/** The KSP option naming the package `mountDefault` goes into. */
const val MOUNT_PACKAGE_OPTION = "netypact.mountPackage"

/**
 * This annotation is the one [qualified] names, not another sharing its simple
 * name. The simple name is compared first because it needs nothing resolved.
 */
internal fun KSAnnotation.isOf(qualified: String): Boolean =
    shortName.asString() == qualified.substringAfterLast('.') &&
        annotationType.resolve().declaration.qualifiedName?.asString() == qualified

/** An `@ApiMapper` class or object. */
internal data class Holder(
    val type: String,
    val packageName: String,
    val symbol: String,
    val internal: Boolean,
)

/**
 * One contract a module serves. [api] writes the implementation that is
 * mounted, given the name the [holder] is reached by: the property read on it,
 * or, at top level, the property read by its package.
 */
internal class Mapping(
    val contract: String,
    val routable: String,
    val holder: Holder?,
    val api: (mapper: String) -> String,
    val at: KSNode,
    val sources: List<KSFile>,
)
