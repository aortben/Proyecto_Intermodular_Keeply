package com.proyecto.keeply;

import com.proyecto.keeply.entities.*;
import com.proyecto.keeply.repositories.*;
import com.proyecto.keeply.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Comprueba que cada usuario solo puede modificar sus propios datos
 * y que la API no devuelve información privada de los demás.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PermisosIntegrationTests {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private ObraRepository obras;
    @Autowired private ItemUsuarioRepository items;
    @Autowired private NotaRepository notas;
    @Autowired private SeguimientoRepository seguimientos;

    private Usuario ana;
    private Usuario luis;
    private Obra obra;
    private ItemUsuario itemDeAna;

    @BeforeEach
    void datos() {
        ana = usuarios.save(usuario("ana"));
        luis = usuarios.save(usuario("luis"));
        obra = obras.save(Obra.builder().titulo("Dune").tipoObra(TipoObra.LIBRO).build());
        itemDeAna = items.save(ItemUsuario.builder().usuario(ana).obra(obra).build());
    }

    private Usuario usuario(String nombre) {
        return Usuario.builder().nombreUsuario(nombre).email(nombre + "@example.com")
                .contrasenaHash(passwordEncoder.encode("secreta-" + nombre)).build();
    }

    private MockHttpServletRequestBuilder como(Usuario u, MockHttpServletRequestBuilder peticion) {
        return peticion.header("Authorization", "Bearer " + jwtService.generateToken(u.getNombreUsuario()));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder peticion, String cuerpo) {
        return peticion.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    // ---------- Autenticación ----------

    @Test
    void registroYLoginDevuelvenToken() throws Exception {
        mvc.perform(json(post("/api/auth/register"),
                "{\"nombreUsuario\":\"nuevo\",\"contrasena\":\"clave123\",\"email\":\"nuevo@example.com\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(json(post("/api/auth/login"), "{\"nombreUsuario\":\"nuevo\",\"contrasena\":\"clave123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void loginConContrasenaIncorrectaDevuelve401() throws Exception {
        mvc.perform(json(post("/api/auth/login"), "{\"nombreUsuario\":\"ana\",\"contrasena\":\"otra\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sinTokenNoSePuedeVerUnaBiblioteca() throws Exception {
        mvc.perform(get("/api/items/usuario/" + ana.getIdUsuario())).andExpect(status().is4xxClientError());
    }

    // ---------- Usuarios ----------

    @Test
    void elPerfilPublicoNoIncluyeEmailNiHash() throws Exception {
        mvc.perform(como(luis, get("/api/usuarios/nombre/ana")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreUsuario").value("ana"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.contrasenaHash").doesNotExist());
    }

    @Test
    void laBibliotecaNoIncluyeDatosPrivadosDelDueno() throws Exception {
        mvc.perform(como(luis, get("/api/items/usuario/" + ana.getIdUsuario())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].obra.titulo").value("Dune"))
                .andExpect(jsonPath("$[0].usuario.email").doesNotExist())
                .andExpect(jsonPath("$[0].usuario.contrasenaHash").doesNotExist());
    }

    @Test
    void soloElDuenoCambiaSuAvatar() throws Exception {
        String url = "/api/usuarios/" + ana.getIdUsuario() + "/avatar";
        mvc.perform(como(luis, json(put(url), "{\"avatarUrl\":\"x\"}"))).andExpect(status().isForbidden());
        mvc.perform(como(ana, json(put(url), "{\"avatarUrl\":\"preset:av1\"}"))).andExpect(status().isOk());
        assertThat(usuarios.findById(ana.getIdUsuario()).orElseThrow().getAvatarUrl()).isEqualTo("preset:av1");
    }

    @Test
    void soloElDuenoCambiaSusBanners() throws Exception {
        String url = "/api/usuarios/" + ana.getIdUsuario() + "/banners";
        mvc.perform(como(luis, json(put(url), "{\"customBanners\":\"{}\"}"))).andExpect(status().isForbidden());
        mvc.perform(como(ana, json(put(url), "{\"customBanners\":\"{}\"}"))).andExpect(status().isOk());
    }

    @Test
    void nadiePuedeSobrescribirNiBorrarLaCuentaDeOtro() throws Exception {
        String url = "/api/usuarios/" + ana.getIdUsuario();
        mvc.perform(como(luis, json(put(url), "{\"nombreUsuario\":\"ana\",\"email\":\"luis2@example.com\"}")))
                .andExpect(status().is4xxClientError());
        mvc.perform(como(luis, delete(url))).andExpect(status().isForbidden());
        assertThat(usuarios.findById(ana.getIdUsuario()).orElseThrow().getEmail()).isEqualTo("ana@example.com");
    }

    // ---------- Biblioteca ----------

    @Test
    void elItemSeCreaSiempreEnLaBibliotecaPropia() throws Exception {
        String cuerpo = "{\"usuario\":{\"idUsuario\":" + ana.getIdUsuario() + "},\"obra\":{\"idObra\":"
                + obra.getIdObra() + "},\"estado\":\"Pendiente\"}";
        mvc.perform(como(luis, json(post("/api/items"), cuerpo))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.nombreUsuario").value("luis"));
        assertThat(items.findByUsuario(ana)).hasSize(1);
    }

    @Test
    void soloElDuenoEditaSuItem() throws Exception {
        String url = "/api/items/" + itemDeAna.getIdItemUsuario();
        String cuerpo = "{\"estado\":\"Completado\",\"valoracionPersonal\":9.5}";
        mvc.perform(como(luis, json(put(url), cuerpo))).andExpect(status().isForbidden());
        mvc.perform(como(ana, json(put(url), cuerpo))).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("Completado"))
                .andExpect(jsonPath("$.obra.titulo").value("Dune"))
                .andExpect(jsonPath("$.usuario.idUsuario").value(ana.getIdUsuario()));
    }

    @Test
    void soloElDuenoBorraSuItem() throws Exception {
        String url = "/api/items/" + itemDeAna.getIdItemUsuario();
        mvc.perform(como(luis, delete(url))).andExpect(status().isForbidden());
        mvc.perform(como(ana, delete(url))).andExpect(status().isNoContent());
    }

    // ---------- Notas ----------

    @Test
    void soloElDuenoDelItemCreaYBorraNotas() throws Exception {
        String cuerpo = "{\"idItemUsuario\":" + itemDeAna.getIdItemUsuario() + ",\"textoNota\":\"hola\"}";
        mvc.perform(como(luis, json(post("/api/notas"), cuerpo))).andExpect(status().isForbidden());
        mvc.perform(como(ana, json(post("/api/notas"), cuerpo))).andExpect(status().isCreated());

        Nota nota = notas.findByItemUsuarioOrderByFechaCreacionDesc(itemDeAna).get(0);
        mvc.perform(como(luis, delete("/api/notas/" + nota.getIdNota()))).andExpect(status().isForbidden());
        mvc.perform(como(ana, delete("/api/notas/" + nota.getIdNota()))).andExpect(status().isNoContent());
    }

    // ---------- Seguimientos ----------

    @Test
    void elSeguidorEsSiempreQuienHaceLaPeticion() throws Exception {
        String cuerpo = "{\"seguidor\":{\"idUsuario\":" + ana.getIdUsuario() + "},\"seguido\":{\"idUsuario\":"
                + ana.getIdUsuario() + "}}";
        mvc.perform(como(luis, json(post("/api/seguimientos"), cuerpo))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.seguidor.idUsuario").value(luis.getIdUsuario()));
    }

    @Test
    void nadiePuedeSeguirseASiMismo() throws Exception {
        String cuerpo = "{\"seguido\":{\"idUsuario\":" + ana.getIdUsuario() + "}}";
        mvc.perform(como(ana, json(post("/api/seguimientos"), cuerpo))).andExpect(status().isBadRequest());
    }

    @Test
    void soloElSeguidorPuedeDejarDeSeguir() throws Exception {
        Seguimiento s = seguimientos.save(Seguimiento.builder().seguidor(ana).seguido(luis).build());
        mvc.perform(como(luis, delete("/api/seguimientos/" + s.getIdSeguimiento()))).andExpect(status().isForbidden());
        mvc.perform(como(ana, delete("/api/seguimientos/" + s.getIdSeguimiento()))).andExpect(status().isNoContent());
    }

    // ---------- Obras y archivos ----------

    @Test
    void lasObrasDelCatalogoNoSePuedenEditarNiBorrar() throws Exception {
        mvc.perform(como(luis, json(put("/api/obras/" + obra.getIdObra()), "{\"titulo\":\"x\",\"tipoObra\":\"LIBRO\"}")))
                .andExpect(status().is4xxClientError());
        mvc.perform(como(luis, delete("/api/obras/" + obra.getIdObra()))).andExpect(status().is4xxClientError());
        assertThat(obras.findById(obra.getIdObra()).orElseThrow().getTitulo()).isEqualTo("Dune");
    }

    @Test
    void elAvatarRechazaExtensionesQueNoSonDeImagen() throws Exception {
        MockMultipartFile html = new MockMultipartFile("file", "avatar.html", "image/png", "<h1>x</h1>".getBytes());
        MockMultipartFile png = new MockMultipartFile("file", "avatar.png", "image/png", new byte[]{1, 2, 3});
        mvc.perform(multipart("/api/archivos/upload/avatar").file(html)).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/archivos/upload/avatar").file(png)).andExpect(status().isOk());
    }
}
