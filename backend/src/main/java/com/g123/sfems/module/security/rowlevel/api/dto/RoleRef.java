package com.g123.sfems.module.security.rowlevel.api.dto;

/** Vai mà chính sách {@code SCOPE} gắn vào. Id null là không gắn vai, dùng cho {@code FILTER}. */
public record RoleRef(Long id) {
}
