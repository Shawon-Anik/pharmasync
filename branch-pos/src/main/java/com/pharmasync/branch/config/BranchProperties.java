package com.pharmasync.branch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings for this branch (C2). Values come from application.properties or the environment. */
@ConfigurationProperties(prefix = "pharmasync.branch")
public record BranchProperties(String id, String headOfficeUrl) {
}
