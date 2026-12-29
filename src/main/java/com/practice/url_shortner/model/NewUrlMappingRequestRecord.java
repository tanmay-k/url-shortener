package com.practice.url_shortner.model;

import com.practice.url_shortner.validator.SafeUrl;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to shorten a URL")
public record NewUrlMappingRequestRecord(
		@Schema(description = "Long URL to shorten, at most 2048 characters. Must use http or https and must not point to a private address.", example = "https://www.example.com/some/long/path") @SafeUrl @Size(max = 2048) String longUrl) {
}
