package com.store.common;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import tools.jackson.databind.ObjectMapper;

/** Writes the contract error body from servlet-level handlers (security entry point / denied handler). */
class JsonErrorWriter {

    private final ObjectMapper mapper;

    JsonErrorWriter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    void write(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(mapper.writeValueAsString(ApiError.of(status, code, message)));
    }
}
