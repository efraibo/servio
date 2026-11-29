// 🔵
package app.servio;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** SRV-45, cenário 3 (ADR-0002, regra 10): as tabelas de sessão são só do Spring Session. */
class TabelasDeSessaoTest {

    /** Cita os nomes sem consultar: é a lista nominal do alerta de consultas sem tenant. */
    private static final Path LISTA_DE_PLATAFORMA = Path.of("src/main/java/app/servio/tenant/AlertaSemTenant.java");

    @Test
    void nenhumCodigoDaAplicacaoCitaAsTabelasDeSessao() throws IOException {
        assertThat(arquivosQueCitam("spring_session")).containsExactly(LISTA_DE_PLATAFORMA);
        // só a linha da lista: uma consulta escrita no mesmo arquivo falha aqui
        assertThat(ler(LISTA_DE_PLATAFORMA).lines().filter(l -> l.contains("spring_session")))
                .singleElement()
                .asString()
                .contains("PLATAFORMA = Set.of(");
    }

    /** Pelo repositório do Spring Session também se chegaria a elas: o login grava pelo contexto de segurança. */
    @Test
    void nenhumCodigoDaAplicacaoUsaORepositorioJdbcDeSessoes() throws IOException {
        assertThat(arquivosQueCitam("org.springframework.session.jdbc"))
                .isEmpty();
    }

    private static List<Path> arquivosQueCitam(String trecho) throws IOException {
        try (var arquivos = Files.walk(Path.of("src/main/java"))) {
            return arquivos.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> ler(p).toLowerCase(Locale.ROOT).contains(trecho))
                    .toList();
        }
    }

    private static String ler(Path arquivo) {
        try {
            return Files.readString(arquivo);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
