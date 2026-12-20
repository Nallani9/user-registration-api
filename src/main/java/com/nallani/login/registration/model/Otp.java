package com.nallani.login.registration.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Otp(String username, @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String code) {
}
