// 🔵
package app.servio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import app.servio.acesso.Autenticador;
import app.servio.acesso.LoginInvalidoException;
import app.servio.acesso.Perfil;
import app.servio.acesso.UsuarioAutenticado;
import app.servio.tenant.ProvisionamentoDeTenant;
import app.servio.tenant.TenantContext;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** SRV-14, cenários 1 a 5 (RN-01, RN-20, RN-21, RN-22; ADR-0002, regras 2, 7 e 8). */
@SpringBootTest
class AutenticadorTest extends ComPostgres {

    private static final String SENHA = "senha-ficticia-1";
    private static final String SENHA_B = "senha-ficticia-b";
    // texto literal da RN-20
    private static final String MENSAGEM =
            "E-mail ou senha inválidos. Após 5 tentativas, o acesso fica bloqueado por 15 minutos.";

    @Autowired
    private Autenticador autenticador;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager gerente;

    @MockitoSpyBean
    private PasswordEncoder codificador;

    @MockitoSpyBean
    private ProvisionamentoDeTenant oficinas;

    private UUID oficinaA;
    private UUID oficinaB;
    private UUID atendente;

    @BeforeEach
    void cria() throws SQLException {
        limpar();
        oficinaA = oficina("oficina-a", true);
        oficinaB = oficina("oficina-b", true);
        var inativa = oficina("oficina-inativa", false);
        atendente = usuario(oficinaA, "atendente@oficina.test", SENHA, true);
        usuario(oficinaA, "desativado@oficina.test", SENHA, false);
        usuario(oficinaB, "so-na-b@oficina.test", SENHA, true);
        // mesmo e-mail nas duas oficinas, senhas diferentes (RN-22)
        usuario(oficinaB, "atendente@oficina.test", SENHA_B, true);
        usuario(inativa, "atendente@oficina.test", SENHA, true);
        clearInvocations(codificador);
    }

    @AfterEach
    void remove() throws SQLException {
        limpar();
    }

    @ParameterizedTest
    @CsvSource({"atendente@oficina.test", "'  Atendente@Oficina.TEST '"})
    void credencialValidaDevolveOPrincipal(String email) {
        assertThat(autenticador.autenticar("oficina-a", email, SENHA))
                .isEqualTo(new UsuarioAutenticado(atendente, oficinaA, Perfil.ATENDENTE));
        assertThat(TenantContext.atual()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULO", textBlock = """
            oficina-a,       atendente@oficina.test,  senha-errada-ficticia
            oficina-a,       ninguem@oficina.test,    senha-ficticia-1
            nao-existe,      atendente@oficina.test,  senha-ficticia-1
            oficina-inativa, atendente@oficina.test,  senha-ficticia-1
            oficina-a,       so-na-b@oficina.test,    senha-ficticia-1
            oficina-a,       atendente@oficina.test,  senha-ficticia-b
            oficina-a,       desativado@oficina.test, senha-ficticia-1
            NULO,            atendente@oficina.test,  senha-ficticia-1
            oficina-a,       NULO,                    senha-ficticia-1
            oficina-a,       atendente@oficina.test,  NULO
            oficina-a,       '',                      ''
            """)
    void qualquerFalhaDaAMesmaRespostaEConfereUmHash(String slug, String email, String senha) {
        assertFalhaGenerica(slug, email, senha);
    }

    /** O PostgreSQL recusa o caractere nulo: a resposta não pode virar outro erro. */
    @Test
    void caractereNuloNaEntradaDaAMesmaResposta() {
        assertFalhaGenerica("oficina-a\0", "atendente@oficina.test", SENHA);
        assertFalhaGenerica("oficina-a", "atendente\0@oficina.test", SENHA);
    }

    /** SRV-45, RN-19: nem a credencial que já exista com senha longa entra. */
    @Test
    void senhaAcimaDe128CaracteresEFalhaSemConferirASenhaDigitada() {
        usuario(oficinaA, "longa@oficina.test", "s".repeat(129), true);
        usuario(oficinaA, "limite@oficina.test", "\uD835\uDD64".repeat(128), true);

        assertThat(autenticador.autenticar("oficina-a", "limite@oficina.test", "\uD835\uDD64".repeat(128)))
                .isNotNull();
        assertFalhaGenerica("oficina-a", "longa@oficina.test", "s".repeat(129));
        var digitada = ArgumentCaptor.forClass(CharSequence.class);
        clearInvocations(codificador);
        assertThatThrownBy(() -> autenticador.autenticar("oficina-a", "longa@oficina.test", "s".repeat(129)))
                .isInstanceOf(LoginInvalidoException.class);
        verify(codificador).matches(digitada.capture(), any());
        assertThat(digitada.getValue()).isEmpty();
    }

    /** RN-22 e RN-24: acima do limite não há o que procurar. */
    @Test
    void emailESlugAcimaDoLimiteDaoAMesmaResposta() {
        var email = "g".repeat(255 - "@oficina.test".length()) + "@oficina.test";
        usuario(oficinaA, email, SENHA, true);

        assertFalhaGenerica("oficina-a", email, SENHA);
        clearInvocations(oficinas);
        assertFalhaGenerica("a".repeat(64), "atendente@oficina.test", SENHA);
        verify(oficinas, never()).consultarPorSlug(any());
    }

    private void assertFalhaGenerica(String slug, String email, String senha) {
        clearInvocations(codificador);
        assertThatThrownBy(() -> autenticador.autenticar(slug, email, senha))
                .isExactlyInstanceOf(LoginInvalidoException.class)
                .hasMessage(MENSAGEM)
                .hasNoCause();
        // com ou sem usuário, confere-se um hash com o mesmo custo: o tempo não revela o motivo
        var conferido = ArgumentCaptor.forClass(String.class);
        verify(codificador).matches(any(), conferido.capture());
        assertThat(parametros(conferido.getValue())).isEqualTo(parametros(codificador.encode("x")));
    }

    /** Algoritmo, versão e custo de um hash Argon2, sem o sal e o resumo. */
    private static String parametros(String hash) {
        assertThat(hash).startsWith("$argon2");
        return hash.substring(0, hash.lastIndexOf('$', hash.lastIndexOf('$') - 1));
    }

    @ParameterizedTest
    @CsvSource({"GESTOR", "MECANICO"})
    void oPrincipalLevaOPerfilGravado(Perfil perfil) {
        var id = usuario(oficinaA, "outro@oficina.test", SENHA, true, perfil.name());

        assertThat(autenticador.autenticar("oficina-a", "outro@oficina.test", SENHA))
                .isEqualTo(new UsuarioAutenticado(id, oficinaA, perfil));
    }

    /** A RN-19 não manda aparar a senha: os espaços das pontas fazem parte dela. */
    @Test
    void espacosNasPontasDaSenhaContam() {
        usuario(oficinaA, "espacos@oficina.test", " " + SENHA + " ", true);

        assertThat(autenticador.autenticar("oficina-a", "espacos@oficina.test", " " + SENHA + " "))
                .isNotNull();
        assertFalhaGenerica("oficina-a", "espacos@oficina.test", SENHA);
        assertFalhaGenerica("oficina-a", "atendente@oficina.test", " " + SENHA);
    }

    /** Numa transação já aberta o tenant não chegaria ao banco, e só o slug existente quebraria. */
    @ParameterizedTest
    @CsvSource({"oficina-a", "nao-existe"})
    void recusaSerChamadoDentroDeUmaTransacao(String slug) {
        var transacao = new TransactionTemplate(gerente);

        assertThatThrownBy(() -> transacao.execute(
                        t -> autenticador.autenticar(slug, "atendente@oficina.test", SENHA)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("fora de transação");
    }

    private UUID oficina(String slug, boolean ativa) throws SQLException {
        var id = UUID.randomUUID();
        comoDono("insert into tenants (id, nome, slug, cor_primaria, cor_secundaria, ativo) values ('" + id
                + "', 'Fictícia', '" + slug + "', '#000000', '#FFFFFF', " + ativa + ")");
        return id;
    }

    private UUID usuario(UUID oficina, String email, String senha, boolean ativo) {
        return usuario(oficina, email, senha, ativo, "ATENDENTE");
    }

    private UUID usuario(UUID oficina, String email, String senha, boolean ativo, String perfil) {
        var id = UUID.randomUUID();
        var hash = codificador.encode(senha);
        TenantContext.executarComo(oficina, () -> new TransactionTemplate(gerente)
                .execute(t -> jdbc.update(
                        "insert into usuarios (tenant_id, id, email, senha_hash, perfil, ativo)"
                                + " values (?, ?, ?, ?, ?, ?)",
                        oficina, id, email, hash, perfil, ativo)));
        return id;
    }

    /** TRUNCATE ignora o RLS: é como o teste esvazia as tabelas entre os casos. */
    private static void limpar() throws SQLException {
        comoDono("truncate tenants cascade");
    }

    private static void comoDono(String comando) throws SQLException {
        try (var dono = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "servio_owner", SENHA_OWNER);
                var sql = dono.createStatement()) {
            sql.execute(comando);
        }
    }
}
