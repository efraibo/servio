// 🔵
package app.servio.acesso;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ControladorDeLoginTest {

    @Test
    void aCredencialNaoSeEscreveComOsDados() {
        var credencial = new ControladorDeLogin.Credencial("atendente@oficina.test", "senha-ficticia-1");

        assertThat(credencial.toString()).doesNotContain("atendente", "senha-ficticia-1");
    }
}
