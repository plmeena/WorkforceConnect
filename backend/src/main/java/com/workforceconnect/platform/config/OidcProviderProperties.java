package com.workforceconnect.platform.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Provider-neutral OIDC client registrations. Each entry is discovered from its
 * issuer metadata; provider-specific endpoints are never embedded in application code.
 */
@ConfigurationProperties(prefix = "workforceconnect.security.oidc")
public class OidcProviderProperties {
    private String defaultRegistrationId = "primary";
    private Map<String, Provider> providers = new LinkedHashMap<>();

    public String getDefaultRegistrationId() { return defaultRegistrationId; }
    public void setDefaultRegistrationId(String value) { this.defaultRegistrationId = value; }
    public Map<String, Provider> getProviders() { return providers; }
    public void setProviders(Map<String, Provider> value) { this.providers = value; }

    public static class Provider {
        private String issuerUri;
        private String clientId;
        private String clientSecret;
        private String clientName;
        private String clientAuthenticationMethod = "client_secret_basic";
        private List<String> scopes = new ArrayList<>(List.of("openid", "profile", "email"));

        public String getIssuerUri() { return issuerUri; }
        public void setIssuerUri(String value) { this.issuerUri = value; }
        public String getClientId() { return clientId; }
        public void setClientId(String value) { this.clientId = value; }
        public String getClientSecret() { return clientSecret; }
        public void setClientSecret(String value) { this.clientSecret = value; }
        public String getClientName() { return clientName; }
        public void setClientName(String value) { this.clientName = value; }
        public String getClientAuthenticationMethod() { return clientAuthenticationMethod; }
        public void setClientAuthenticationMethod(String value) { this.clientAuthenticationMethod = value; }
        public List<String> getScopes() { return scopes; }
        public void setScopes(List<String> value) { this.scopes = value; }
    }
}
