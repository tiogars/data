package fr.tiogars.data.mcp;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import fr.tiogars.data.settings.LocalAccountAuthentication;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Isole les jetons d'agent de l'authentification JWT des humains. */
@Configuration(proxyBeanMethods = false)
class McpSecurityConfiguration {
    static final String ADMIN = "/mcp-admin";
    static final String REVIEW = "/mcp-review";
    static final String REVIEW_ROLE = "MCP_REVIEWER";

    @Bean
    @Order(1)
    SecurityFilterChain mcpAgentSecurity(HttpSecurity http, McpAccessService access,
        @Value("${data.mcp.allowed-origins:}") String origins) throws Exception {
        Set<String> allowedOrigins = Arrays.stream(origins.split(",")).map(String::trim)
            .filter(origin -> !origin.isEmpty()).map(McpSecurityConfiguration::httpsOrigin)
            .collect(Collectors.toUnmodifiableSet());
        return stateless(http.securityMatcher(McpTransportConfiguration.PATH, "/mcp/**"))
            .addFilterBefore(new AgentFilter(access, allowedOrigins), AuthorizationFilter.class)
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
            .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain mcpHumanSecurity(HttpSecurity http, LocalAccountAuthentication local,
        @Value("${data.mcp.oidc.issuer:}") String oidcIssuer,
        @Value("${data.mcp.oidc.jwk-set-uri:}") String jwks,
        @Value("${data.mcp.oidc.client-id:data-gateway}") String clientId,
        @Value("${data.mcp.oidc.audience:data-gateway}") String audience) throws Exception {
        Map<String, AuthenticationManager> managers = new HashMap<>();
        managers.put(local.issuer(), local.manager());
        if (!oidcIssuer.isBlank() || !jwks.isBlank()) {
            if (oidcIssuer.isBlank() || jwks.isBlank() || audience.isBlank() || clientId.isBlank()
                || local.issuer().equals(oidcIssuer)) {
                throw new IllegalArgumentException("Configuration OIDC MCP incomplete ou ambigue.");
            }
            managers.put(oidcIssuer, oidcManager(oidcIssuer, jwks, clientId, audience));
        }
        var paths = PathPatternRequestMatcher.withDefaults();
        return stateless(http.securityMatchers(matchers -> matchers
            .requestMatchers(ADMIN, ADMIN + "/**", REVIEW, REVIEW + "/**")
            .requestMatchers(paths.matcher(HttpMethod.POST, "/user-account"),
                paths.matcher(HttpMethod.PUT, "/user-account/{id}"),
                paths.matcher(HttpMethod.DELETE, "/user-account/{id}"))))
            .oauth2ResourceServer(server -> server.authenticationManagerResolver(
                new JwtIssuerAuthenticationManagerResolver(managers::get)))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(REVIEW, REVIEW + "/**").hasRole(REVIEW_ROLE)
                .anyRequest().hasRole("ADMIN"))
            .build();
    }

    @Bean
    @Order(3)
    SecurityFilterChain rejectAgentTokensOutsideMcp(HttpSecurity http) throws Exception {
        return stateless(http.securityMatcher(request -> Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION)).stream()
            .anyMatch(value -> value.regionMatches(true, 0, "Bearer mcp_", 0, 11))))
            .authorizeHttpRequests(auth -> auth.anyRequest().denyAll())
            .build();
    }

    private static HttpSecurity stateless(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }

    private static String httpsOrigin(String value) {
        URI origin = URI.create(value);
        if (!"https".equals(origin.getScheme()) || origin.getHost() == null || !origin.getRawPath().isEmpty()
            || origin.getRawQuery() != null || origin.getRawFragment() != null || origin.getRawUserInfo() != null) {
            throw new IllegalArgumentException("Une origine MCP doit etre une origine HTTPS exacte, sans chemin.");
        }
        return value;
    }

    private static AuthenticationManager oidcManager(String issuer, String jwks, String clientId, String audience) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(jwks).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
            new JwtClaimValidator<List<String>>("aud", audiences -> audiences != null && audiences.contains(audience))));
        return oidcProvider(decoder, clientId)::authenticate;
    }

    private static JwtAuthenticationProvider oidcProvider(JwtDecoder decoder, String clientId) {
        JwtAuthenticationProvider provider = new JwtAuthenticationProvider(decoder);
        provider.setJwtAuthenticationConverter(jwt -> {
            var authorities = new HashSet<SimpleGrantedAuthority>();
            addOidcRoles(jwt.getClaim("realm_access"), authorities);
            if (jwt.getClaim("resource_access") instanceof Map<?, ?> resources) {
                addOidcRoles(resources.get(clientId), authorities);
            }
            return new JwtAuthenticationToken(jwt, authorities);
        });
        return provider;
    }

    private static void addOidcRoles(Object claim, Set<SimpleGrantedAuthority> authorities) {
        if (claim instanceof Map<?, ?> map && map.get("roles") instanceof List<?> roles) {
            if (roles.contains("gateway-admin")) {
                authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
            }
            if (roles.contains("mcp-reviewer")) {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + REVIEW_ROLE));
            }
        }
    }

    private static final class AgentFilter extends OncePerRequestFilter {
        private final McpAccessService access;
        private final Set<String> allowedOrigins;

        private AgentFilter(McpAccessService access, Set<String> allowedOrigins) {
            this.access = access;
            this.allowedOrigins = allowedOrigins;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
            if (!request.getRequestURI().equals(request.getContextPath() + McpTransportConfiguration.PATH)) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            var origins = Collections.list(request.getHeaders(HttpHeaders.ORIGIN));
            if (!origins.isEmpty() && (origins.size() != 1 || !allowedOrigins.contains(origins.getFirst()))) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            var credentials = Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION));
            var agent = credentials.size() == 1 ? access.authenticate(credentials.getFirst())
                : Optional.<McpAccessService.Agent>empty();
            if (agent.isEmpty()) {
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            request.setAttribute(McpTransportConfiguration.AGENT, agent.orElseThrow());
            chain.doFilter(request, response);
        }
    }
}
