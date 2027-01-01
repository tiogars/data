package fr.tiogars.data.settings.useraccount.services;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import fr.tiogars.data.settings.useraccount.forms.UserAccountCreationForm;
import fr.tiogars.data.settings.useraccount.repositories.UserAccountRepository;

/** Initialise le premier administrateur local a partir d'un fichier secret provisionne. */
@Component
@ConditionalOnProperty(name = "data.auth.bootstrap.password-file")
class LocalAdminBootstrap implements ApplicationRunner {
    private final UserAccountRepository accounts;
    private final UserAccountCreationService creation;
    private final String username;
    private final Path passwordFile;

    LocalAdminBootstrap(UserAccountRepository accounts, UserAccountCreationService creation,
        @Value("${data.auth.bootstrap.username}") String username,
        @Value("${data.auth.bootstrap.password-file}") Path passwordFile) {
        this.accounts = accounts;
        this.creation = creation;
        this.username = username;
        this.passwordFile = passwordFile;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (accounts.existsByRole("ADMIN")) {
            return;
        }
        byte[] secret;
        try (var input = Files.newInputStream(passwordFile)) {
            secret = input.readNBytes(1025);
        }
        String password = new String(secret, StandardCharsets.UTF_8).strip();
        java.util.Arrays.fill(secret, (byte) 0);
        if (password.length() < 16 || secret.length > 1024) {
            throw new IllegalArgumentException("Le secret d'initialisation doit faire au plus 1024 octets et contenir au moins 16 caracteres.");
        }
        var form = new UserAccountCreationForm();
        form.setUsername(username);
        form.setPassword(password);
        form.setRole("ADMIN");
        form.setEnabled(true);
        creation.createUserAccount(form);
    }
}
