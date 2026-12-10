package com.estatevista.auth.oauth;

import java.util.Set;

public final class GoogleOAuthConstants {
    public static final String PROVIDER = "GOOGLE";
    public static final String REGISTRATION_ID = "google";
    public static final String CALLBACK_PATH = "/login/oauth2/code/google";
    static final String AUTHORIZATION_PATH = "/oauth2/authorization/google";
    public static final Set<String> ALLOWED_LINK_ROLES = Set.of("BUYER");
    private GoogleOAuthConstants() {}
}
