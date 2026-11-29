// 🔵
package app.servio;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** O que o MockMvc não mostra: a passagem pela página de erro do servidor. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginEmPortaRealTest extends ComPostgres {

    @LocalServerPort
    private int porta;

    /** O CSRF padrão grava o token numa sessão anônima (a SRV-15 ajusta). */
    @AfterEach
    void remove() throws SQLException {
        try (var dono = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "servio_owner", SENHA_OWNER);
                var sql = dono.createStatement()) {
            sql.execute("truncate spring_session cascade");
        }
    }

    @Test
    void aRecusaDoCsrfChegaComo403() throws Exception {
        var requisicao = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/oficina-a/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build();

        try (var cliente = HttpClient.newHttpClient()) {
            assertThat(cliente.send(requisicao, HttpResponse.BodyHandlers.discarding()).statusCode())
                    .isEqualTo(403);
        }
    }
}
