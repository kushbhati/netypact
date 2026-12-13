package io.github.kushbhati.netypact.validation

import io.github.kushbhati.netypact.dto.RequestDto

fun RequestDto.validate(): List<String> {
    val errors = mutableListOf<String>()
    this.validate(errors)
    return errors
}

fun MutableList<String>.validateNested(path: String, child: RequestDto?) {
    child?.validate()?.forEach { add("$path: $it") }
}

fun MutableList<String>.validateNested(path: String, children: List<RequestDto>?) {
    children?.forEachIndexed { index, child -> validateNested("$path[$index]", child) }
}
