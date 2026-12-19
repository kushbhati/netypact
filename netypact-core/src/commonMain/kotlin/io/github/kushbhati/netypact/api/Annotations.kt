package io.github.kushbhati.netypact.api

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
annotation class ApiContract(
    val verb: HttpVerb,
    val path: String = "",
    val success: Int = 200,
    val empty: Int = 204,
)

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class ApiPath(val path: String)

@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.SOURCE)
annotation class PathParam(val name: String = "")

@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.SOURCE)
annotation class QueryParam(val name: String = "")

@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.SOURCE)
annotation class RequestHeader(val name: String = "")

@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.SOURCE)
annotation class RequestBody

/**
 * Marks a `val` holding an implementation of a contract, so `netypact-ksp`
 * writes the mounting for it. The contract is read from the property's type,
 * usually inferred: `@ApiMapping val login = SessionApi.Login { body -> ... }`.
 *
 * A top-level mapping is mounted by the generated `mountDefault()`. A mapping
 * inside a class or object marked [ApiMapper] is mounted by the generated
 * `mount(thatMapper)`.
 */
@Target(AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.SOURCE)
annotation class ApiMapping

/**
 * Marks a class or object that holds [ApiMapping] properties, so they are
 * mounted together by the generated `mount(thatMapper)`. An object is
 * mounted by name; a class is mounted through an instance passed in.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class ApiMapper
