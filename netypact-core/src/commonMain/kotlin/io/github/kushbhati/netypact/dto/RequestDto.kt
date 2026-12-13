package io.github.kushbhati.netypact.dto

interface RequestDto {
    fun validate(errors: MutableList<String>)
}