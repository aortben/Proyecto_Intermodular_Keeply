package com.proyecto.keeply;

import com.proyecto.keeply.entities.*;
import com.proyecto.keeply.repositories.*;
import com.proyecto.keeply.security.JwtService;
import com.proyecto.keeply.services.GoogleBooksService;
import com.proyecto.keeply.services.JikanService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Comprueba que la biblioteca guarda la obra correcta, sin duplicados ni valoraciones imposibles,
 * que una cuenta con datos se puede borrar y que las búsquedas llegan bien escritas a las APIs externas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BibliotecaIntegrationTests {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private EntityManager em;
    @Autowired private RestTemplate restTemplate;
    @Autowired private JikanService jikanService;
    @Autowired private GoogleBooksService googleBooksService;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private ObraRepository obras;
    @Autowired private ItemUsuarioRepository items;
    @Autowired private NotaRepository notas;
    @Autowired private SeguimientoRepository seguimientos;

    private Usuario ana;
    private Usuario luis;
    private Obra pelicula;

    @BeforeEach
    void datos() {
        ana = usuarios.save(usuario("ana"));
        luis = usuarios.save(usuario("luis"));
        pelicula = obras.save(Obra.builder().titulo("Fight Club").tipoObra(TipoObra.PELICULA).idExternoApi("550").build());
    }

    private Usuario usuario(String nombre) {
        return Usuario.builder().nombreUsuario(nombre).email(nombre + "@example.com").contrasenaHash("x").build();
    }

    private MockHttpServletRequestBuilder comoAna(MockHttpServletRequestBuilder peticion) {
        return peticion.header("Authorization", "Bearer " + jwtService.generateToken("ana"));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder peticion, String cuerpo) {
        return comoAna(peticion).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private String item(String valoracion) {
        return "{\"obra\":{\"idObra\":" + pelicula.getIdObra() + "},\"estado\":\"Completado\",\"valoracionPersonal\":"
                + valoracion + "}";
    }

    @Test
    void dosObrasDeDistintoTipoPuedenCompartirIdExterno() throws Exception {
        mvc.perform(json(post("/api/obras"), "{\"titulo\":\"Un juego\",\"tipoObra\":\"VIDEOJUEGO\",\"idExternoApi\":\"550\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.titulo").value("Un juego"));
    }

    @Test
    void laMismaObraSeReutiliza() throws Exception {
        mvc.perform(json(post("/api/obras"), "{\"titulo\":\"Fight Club\",\"tipoObra\":\"PELICULA\",\"idExternoApi\":\"550\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.idObra").value(pelicula.getIdObra()));
    }

    @Test
    void unaObraNoSeGuardaDosVecesEnLaMismaBiblioteca() throws Exception {
        mvc.perform(json(post("/api/items"), item("8"))).andExpect(status().isCreated());
        mvc.perform(json(post("/api/items"), item("8"))).andExpect(status().isOk());
        assertThat(items.findByUsuario(ana)).hasSize(1);
    }

    @Test
    void laValoracionDebeEstarEntreUnoYDiez() throws Exception {
        for (String invalida : new String[]{"0", "10.5", "-1"}) {
            mvc.perform(json(post("/api/items"), item(invalida))).andExpect(status().isBadRequest());
        }
        mvc.perform(json(post("/api/items"), item("null"))).andExpect(status().isCreated());

        String url = "/api/items/" + items.findByUsuario(ana).get(0).getIdItemUsuario();
        mvc.perform(json(put(url), item("11"))).andExpect(status().isBadRequest());
        mvc.perform(json(put(url), item("10"))).andExpect(status().isOk());
    }

    @Test
    void unItemSinObraSeRechaza() throws Exception {
        mvc.perform(json(post("/api/items"), "{\"estado\":\"Pendiente\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void borrarLaCuentaBorraTambienSusDatosPeroNoLosDeOtros() throws Exception {
        ItemUsuario deAna = items.save(ItemUsuario.builder().usuario(ana).obra(pelicula).build());
        ItemUsuario deLuis = items.save(ItemUsuario.builder().usuario(luis).obra(pelicula).build());
        notas.save(Nota.builder().itemUsuario(deAna).textoNota("hola").build());
        seguimientos.save(Seguimiento.builder().seguidor(ana).seguido(luis).build());
        seguimientos.save(Seguimiento.builder().seguidor(luis).seguido(ana).build());
        // Vacía la memoria de Hibernate para trabajar con lo que hay de verdad en la base de datos
        em.flush();
        em.clear();

        mvc.perform(comoAna(delete("/api/usuarios/" + ana.getIdUsuario()))).andExpect(status().isNoContent());
        em.flush();
        em.clear();

        assertThat(usuarios.existsById(ana.getIdUsuario())).isFalse();
        assertThat(notas.count()).isZero();
        assertThat(seguimientos.count()).isZero();
        assertThat(items.findAll()).extracting(ItemUsuario::getIdItemUsuario).containsExactly(deLuis.getIdItemUsuario());
        assertThat(obras.existsById(pelicula.getIdObra())).isTrue();
    }

    @Test
    void losSimbolosDeLaBusquedaSeCodificanEnLaUrl() {
        MockRestServiceServer api = MockRestServiceServer.createServer(restTemplate);
        api.expect(requestTo(URI.create("https://api.jikan.moe/v4/anime?q=Tom%20%26%20Jerry%20%2B%20a%C3%B1o&limit=15")))
                .andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));
        api.expect(requestTo(URI.create(
                "https://www.googleapis.com/books/v1/volumes?q=A%26B+subject:comics&maxResults=15&langRestrict=es")))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        jikanService.buscarAnimes("Tom & Jerry + año");
        googleBooksService.buscarComics("A&B");

        api.verify();
    }
}
