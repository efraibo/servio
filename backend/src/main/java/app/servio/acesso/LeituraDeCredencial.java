// 🔵
package app.servio.acesso;

import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A transação da leitura, dentro do tenant já definido: o RLS esconde as outras oficinas. */
@Component
class LeituraDeCredencial {

    private final Usuarios usuarios;

    LeituraDeCredencial(Usuarios usuarios) {
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public Optional<Usuario> porEmail(String email) {
        return usuarios.findByEmail(email);
    }
}
