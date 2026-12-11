package com.senac.estoque.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.senac.estoque.dto.UsuarioResponse;
import com.senac.estoque.model.Usuario;
import org.junit.jupiter.api.Test;

import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;

class UsuarioJsonSecurityTest {
    private static final String PASSWORD = "Sensitive-Plaintext-Password";
    private static final String PASSWORD_HASH = "$2a$12$test-only-hash-must-not-leak";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void entityAndApiResponseNeverExposePasswordOrPasswordHash() throws Exception {
        Usuario usuario = new Usuario(7L, "Pessoa Teste", "pessoa@example.test", PASSWORD_HASH, "ADMIN");
        usuario.setPermissoes(Set.of("CONSULTAR_HISTORICO_PROPRIO"));

        JsonNode entityJson = objectMapper.readTree(objectMapper.writeValueAsBytes(usuario));
        assertNoCredentialProperties(entityJson);
        assertFalse(entityJson.toString().contains(PASSWORD));
        assertFalse(entityJson.toString().contains(PASSWORD_HASH));

        JsonNode responseJson = objectMapper.readTree(
                objectMapper.writeValueAsBytes(UsuarioResponse.from(usuario)));
        assertNoCredentialProperties(responseJson);
        assertFalse(responseJson.toString().contains(PASSWORD));
        assertFalse(responseJson.toString().contains(PASSWORD_HASH));
    }

    private void assertNoCredentialProperties(JsonNode node) {
        if (node.isObject()) {
            Iterator<String> names = node.fieldNames();
            while (names.hasNext()) {
                String name = names.next().toLowerCase(Locale.ROOT);
                assertFalse(Set.of("senha", "password", "hash", "senhahash", "passwordhash").contains(name),
                        "JSON must not expose a password or password-hash property: " + name);
            }
            node.elements().forEachRemaining(this::assertNoCredentialProperties);
        } else if (node.isArray()) {
            node.elements().forEachRemaining(this::assertNoCredentialProperties);
        }
    }
}
