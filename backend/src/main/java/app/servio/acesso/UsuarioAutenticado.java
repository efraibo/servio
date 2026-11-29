// 🔵
package app.servio.acesso;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.UUID;
import org.springframework.security.core.AuthenticatedPrincipal;

/** O principal: quem é, de qual oficina e com que perfil. É o que a sessão guarda. */
public record UsuarioAutenticado(UUID usuario, UUID tenant, Perfil perfil) implements AuthenticatedPrincipal {

    /** O id do usuário, único entre oficinas: é por ele que as sessões são achadas (ADR-0002, regra 14). */
    @Override
    @JsonIgnore
    public String getName() {
        return usuario.toString();
    }
}
