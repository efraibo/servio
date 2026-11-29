// 🔵
package app.servio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import app.servio.acesso.Perfil;
import app.servio.acesso.UsuarioAutenticado;
import app.servio.tenant.TenantContext;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** SRV-45, cenários 1 e 2 (RN-01, RN-20, RN-21; ADR-0002, regras 3, 7, 9 e 14). */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class LoginPelaApiTest extends ComPostgres {

    private static final String SENHA = "senha-ficticia-1";
    // texto literal da RN-20
    private static final String CORPO_DE_FALHA = "{\"mensagem\":"
            + "\"E-mail ou senha inválidos. Após 5 tentativas, o acesso fica bloqueado por 15 minutos.\"}";

    @Autowired
    private MockMvc api;

    @Autowired
    private ApplicationContext contexto;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager gerente;

    @Autowired
    private PasswordEncoder codificador;

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessoes;

    private UUID oficinaA;
    private UUID atendente;

    @BeforeEach
    void cria() throws SQLException {
        limpar();
        oficinaA = oficina("oficina-a", true);
        var oficinaB = oficina("oficina-b", true);
        var inativa = oficina("oficina-inativa", false);
        atendente = usuario(oficinaA, "atendente@oficina.test");
        usuario(oficinaB, "so-na-b@oficina.test");
        usuario(inativa, "atendente@oficina.test");
    }

    @AfterEach
    void remove() throws SQLException {
        limpar();
    }

    @Test
    void loginValidoCriaASessaoNoPostgresComOPrincipalEmJson() throws Exception {
        var resposta = entrar("oficina-a", corpo("atendente@oficina.test", SENHA));

        assertThat(resposta.getStatus()).isEqualTo(204);
        assertThat(contar("spring_session")).isEqualTo(1);
        var atributos = atributos();
        assertThat(atributos).containsKey("SPRING_SECURITY_CONTEXT");
        assertThat(atributos.get("SPRING_SECURITY_CONTEXT"))
                .startsWith("{")
                .contains(atendente.toString(), oficinaA.toString(), "ATENDENTE")
                .doesNotContain(SENHA, "argon2");

        // o que foi gravado volta como o mesmo principal, indexado pelo id do usuário
        var doUsuario = sessoes.findByPrincipalName(atendente.toString());
        assertThat(doUsuario).hasSize(1);
        SecurityContext contexto = doUsuario.values().iterator().next().getAttribute("SPRING_SECURITY_CONTEXT");
        assertThat(contexto.getAuthentication().isAuthenticated()).isTrue();
        assertThat(contexto.getAuthentication().getPrincipal())
                .isEqualTo(new UsuarioAutenticado(atendente, oficinaA, Perfil.ATENDENTE));
        assertThat(contexto.getAuthentication().getAuthorities())
                .extracting(Object::toString)
                .contains("ROLE_ATENDENTE");
        assertThat(TenantContext.atual()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            oficina-a       | {"email":"atendente@oficina.test","senha":"senha-errada-ficticia"}
            oficina-a       | {"email":"ninguem@oficina.test","senha":"senha-ficticia-1"}
            nao-existe      | {"email":"atendente@oficina.test","senha":"senha-ficticia-1"}
            oficina-inativa | {"email":"atendente@oficina.test","senha":"senha-ficticia-1"}
            oficina-a       | {"email":"so-na-b@oficina.test","senha":"senha-ficticia-1"}
            oficina-a       | {"email":"atendente@oficina.test"}
            oficina-a       | {}
            """)
    void qualquerFalhaDa401ComOMesmoCorpoESemSessao(String slug, String corpo) throws Exception {
        var resposta = entrar(slug, corpo);

        assertThat(resposta.getStatus()).isEqualTo(401);
        assertThat(resposta.getContentType()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);
        assertThat(resposta.getContentAsString(StandardCharsets.UTF_8)).isEqualTo(CORPO_DE_FALHA);
        assertThat(resposta.getHeader("Set-Cookie")).isNull();
        assertThat(contar("spring_session")).isZero();
    }

    /** A mensagem do leitor de JSON cita o que leu, que pode ser a senha. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"email":"a@oficina.test","senha":SegredoFicticio123}
            "SegredoFicticio123"
            """)
    void corpoIlegivelDa400SemLevarOConteudoAoLog(String corpo, CapturedOutput saida) throws Exception {
        var resposta = entrar("oficina-a", corpo);

        assertThat(resposta.getStatus()).isEqualTo(400);
        assertThat(resposta.getContentAsString(StandardCharsets.UTF_8)).doesNotContain("SegredoFicticio");
        assertThat(saida.getAll()).doesNotContain("SegredoFicticio");
        assertThat(contar("spring_session")).isZero();
    }

    /** Sem isso o Spring Boot cria um usuário "user" e escreve a senha dele no log. */
    @Test
    void naoHaUsuarioPadraoDoSpringBoot() {
        assertThat(contexto.getBeanNamesForType(UserDetailsService.class)).isEmpty();
    }

    /** A SRV-15 ajusta o CSRF; até lá vale o padrão. */
    @Test
    void semTokenCsrfNaoEntra() throws Exception {
        var resposta = api.perform(post("/api/oficina-a/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("atendente@oficina.test", SENHA)))
                .andReturn()
                .getResponse();

        assertThat(resposta.getStatus()).isEqualTo(403);
        assertThat(sessoes.findByPrincipalName(atendente.toString())).isEmpty();
    }

    @Test
    void oRestoDaApiExigeSessaoENaoCriaUma() throws Exception {
        var resposta = api.perform(get("/api/oficina-a/qualquer")).andReturn().getResponse();

        assertThat(resposta.getStatus()).isEqualTo(401);
        assertThat(contar("spring_session")).isZero();
    }

    private MockHttpServletResponse entrar(String slug, String corpo) throws Exception {
        return api.perform(post("/api/{slug}/login", slug)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andReturn()
                .getResponse();
    }

    private static String corpo(String email, String senha) {
        return "{\"email\":\"" + email + "\",\"senha\":\"" + senha + "\"}";
    }

    private UUID oficina(String slug, boolean ativa) throws SQLException {
        var id = UUID.randomUUID();
        comoDono("insert into tenants (id, nome, slug, cor_primaria, cor_secundaria, ativo) values ('" + id
                + "', 'Fictícia', '" + slug + "', '#000000', '#FFFFFF', " + ativa + ")");
        return id;
    }

    private UUID usuario(UUID oficina, String email) {
        var id = UUID.randomUUID();
        var hash = codificador.encode(SENHA);
        TenantContext.executarComo(oficina, () -> new TransactionTemplate(gerente)
                .execute(t -> jdbc.update(
                        "insert into usuarios (tenant_id, id, email, senha_hash, perfil) values (?, ?, ?, ?, ?)",
                        oficina, id, email, hash, "ATENDENTE")));
        return id;
    }

    // as consultas de sessão são do teste: o código da aplicação não toca nestas tabelas
    private static int contar(String tabela) throws SQLException {
        return Integer.parseInt(consultar("select count(*), '' from " + tabela).getFirst().getKey());
    }

    private static Map<String, String> atributos() throws SQLException {
        return consultar("select attribute_name, convert_from(attribute_bytes, 'UTF8') from spring_session_attributes")
                .stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static List<Map.Entry<String, String>> consultar(String consulta) throws SQLException {
        try (var dono = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "servio_owner", SENHA_OWNER);
                var sql = dono.createStatement();
                var r = sql.executeQuery(consulta)) {
            var linhas = new ArrayList<Map.Entry<String, String>>();
            while (r.next()) {
                linhas.add(Map.entry(r.getString(1), r.getString(2)));
            }
            return linhas;
        }
    }

    private static void limpar() throws SQLException {
        comoDono("truncate tenants cascade");
        comoDono("truncate spring_session cascade");
    }

    private static void comoDono(String comando) throws SQLException {
        try (var dono = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "servio_owner", SENHA_OWNER);
                var sql = dono.createStatement()) {
            sql.execute(comando);
        }
    }
}
