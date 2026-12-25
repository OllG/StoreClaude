package com.store.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/** Error body used for every 4xx/5xx response. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(int status, String code, String message, Map<String, String> fieldErrors) {

    public static ApiError of(int status, String code, String message) {
        return new ApiError(status, code, message, null);
    }
}
