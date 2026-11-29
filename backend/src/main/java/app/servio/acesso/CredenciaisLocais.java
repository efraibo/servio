// 🔵
package app.servio.acesso;

import app.servio.tenant.ProvisionamentoDeTenant;
import app.servio.tenant.Tenant;
import app.servio.tenant.TenantContext;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Credenciais guardadas na própria aplicação (ADR-0002, regra 2). O slug só localiza a credencial; quem
 * prova o acesso é a senha (regra 3). Sem {@code @Transactional} aqui: o tenant precisa estar definido
 * antes de a transação abrir, e o hash é conferido sem segurar conexão.
 */
@Service
class CredenciaisLocais implements Autenticador {

    private final ProvisionamentoDeTenant oficinas;
    private final LeituraDeCredencial leitura;
    private final PasswordEncoder codificador;
    // conferido quando não há usuário, para a resposta levar o mesmo tempo (regra 7)
    private final String hashFicticio;

    CredenciaisLocais(ProvisionamentoDeTenant oficinas, LeituraDeCredencial leitura, PasswordEncoder codificador) {
        this.oficinas = oficinas;
        this.leitura = leitura;
        this.codificador = codificador;
        this.hashFicticio = codificador.encode(UUID.randomUUID().toString());
    }

    @Override
    public UsuarioAutenticado autenticar(String slug, String email, String senha) {
        // vale para qualquer slug: senão, só o existente falharia diferente dos outros (RN-20)
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("autentique fora de transação");
        }
        var oficina = oficinaAtiva(slug);
        var usuario = oficina.flatMap(id -> usuario(id, email));
        // senha acima do limite não é processada: confere-se a vazia, e a entrada falha (RN-19)
        var aceitavel = senha != null && RegrasDeEntrada.cabe(senha, RegrasDeEntrada.TAMANHO_MAXIMO_DA_SENHA);
        var confere = codificador.matches(
                aceitavel ? senha : "", usuario.map(Usuario::senhaHash).orElse(hashFicticio));
        if (!aceitavel || !confere || usuario.isEmpty() || !usuario.get().ativo()) {
            throw new LoginInvalidoException();
        }
        return new UsuarioAutenticado(
                usuario.get().id(), oficina.orElseThrow(), usuario.get().perfil());
    }

    private Optional<UUID> oficinaAtiva(String slug) {
        if (!consultavel(slug) || !RegrasDeEntrada.cabe(slug, RegrasDeEntrada.TAMANHO_MAXIMO_DO_SLUG)) {
            return Optional.empty();
        }
        return oficinas.consultarPorSlug(slug).filter(Tenant::ativo).map(Tenant::id);
    }

    private Optional<Usuario> usuario(UUID oficina, String email) {
        if (!consultavel(email)) {
            return Optional.empty();
        }
        // como é gravado: sem os espaços das pontas e em minúsculas (RN-22)
        var normalizado = email.strip().toLowerCase(Locale.ROOT);
        if (!RegrasDeEntrada.cabe(normalizado, RegrasDeEntrada.TAMANHO_MAXIMO_DO_EMAIL)) {
            return Optional.empty();
        }
        return TenantContext.executarComo(oficina, () -> leitura.porEmail(normalizado));
    }

    // o PostgreSQL recusa o caractere nulo com erro, que sairia diferente das outras falhas
    private static boolean consultavel(String texto) {
        return texto != null && texto.indexOf('\0') < 0;
    }
}
