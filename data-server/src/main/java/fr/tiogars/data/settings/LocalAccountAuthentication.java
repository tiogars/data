package fr.tiogars.data.settings;

import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import fr.tiogars.data.settings.auth.services.AuthTokenService;
import fr.tiogars.data.settings.useraccount.repositories.UserAccountRepository;

/** Valide localement les JWT et verifie que les droits du compte sont encore valides. */
@Component
public class LocalAccountAuthentication {
    private final String issuer;
    private final AuthenticationManager manager;

    LocalAccountAuthentication(AuthTokenService tokens, UserAccountRepository accounts,
        @Value("${data.auth.jwt.issuer:data-server}") String issuer) {
        this.issuer = issuer;
        var decoder = NimbusJwtDecoder.withPublicKey(tokens.verificationKey()).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        JwtAuthenticationProvider provider = new JwtAuthenticationProvider(decoder);
        provider.setJwtAuthenticationConverter(jwt -> {
            List<String> signedRoles = jwt.getClaimAsStringList("roles");
            var roles = Optional.ofNullable(jwt.getClaimAsString("account_id")).flatMap(accounts::findById)
                .filter(account -> account.isEnabled() && account.getUsername().equals(jwt.getSubject())
                    && signedRoles != null && signedRoles.contains(account.getRole()))
                .map(account -> List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole())))
                .orElseGet(List::of);
            return new JwtAuthenticationToken(jwt, roles);
        });
        this.manager = provider::authenticate;
    }

    /** Retourne l'emetteur des jetons locaux. */
    public String issuer() {
        return issuer;
    }

    /** Retourne le gestionnaire d'authentification des comptes locaux. */
    public AuthenticationManager manager() {
        return manager;
    }
}
