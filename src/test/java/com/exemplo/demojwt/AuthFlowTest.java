package com.exemplo.demojwt;

import com.exemplo.demojwt.job.SessionCleanupJob;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SessionCleanupJob sessionCleanupJob;

    @Test
    void loginComSenhaErrada_retorna401() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"maria\",\"password\":\"errada\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void semAccessToken_retorna401() throws Exception {
        mvc.perform(get("/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void fluxoLoginMeRefreshLogout() throws Exception {
        MockHttpServletResponse login = login("maria");
        String accessToken = JsonPath.read(login.getContentAsString(), "$.accessToken");
        Cookie refreshCookie = login.getCookie("refresh_token");

        // access token valido: 200
        mvc.perform(get("/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("maria"));

        // maria e USER, nao ADMIN: 403
        mvc.perform(get("/users").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden());

        // refresh token valido: novo access token
        mvc.perform(post("/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString());

        // logout: 204 e cookie apagado
        mvc.perform(post("/auth/logout").cookie(refreshCookie))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("refresh_token", 0));

        // a sessao foi apagada do banco: o refresh token nao vale mais
        mvc.perform(post("/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenExpirado_retorna401() throws Exception {
        Cookie refreshCookie = login("maria").getCookie("refresh_token");

        // simula a passagem dos 7 dias
        jdbc.update("UPDATE sessions SET expires_at = DATEADD('DAY', -1, CURRENT_TIMESTAMP) WHERE refresh_token = ?",
                refreshCookie.getValue());

        mvc.perform(post("/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(status().reason("Refresh token expirado"));
    }

    @Test
    void jobDeLimpeza_apagaSoAsSessoesExpiradas() throws Exception {
        String expirada = login("maria").getCookie("refresh_token").getValue();
        String valida = login("maria").getCookie("refresh_token").getValue();
        jdbc.update("UPDATE sessions SET expires_at = DATEADD('DAY', -1, CURRENT_TIMESTAMP) WHERE refresh_token = ?",
                expirada);

        sessionCleanupJob.deleteExpiredSessions();   // chama o job direto, sem esperar a cron

        String sql = "SELECT COUNT(*) FROM sessions WHERE refresh_token = ?";
        assertEquals(0, jdbc.queryForObject(sql, Integer.class, expirada));
        assertEquals(1, jdbc.queryForObject(sql, Integer.class, valida));
    }

    @Test
    void adminCriaUsuario_eNovoUsuarioConsegueLogar() throws Exception {
        String adminToken = JsonPath.read(login("admin").getContentAsString(), "$.accessToken");

        mvc.perform(post("/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"joao\",\"password\":\"123\",\"roles\":[\"USER\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist());

        mvc.perform(get("/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username == 'joao')]").exists());

        login("joao");
    }

    private MockHttpServletResponse login(String username) throws Exception {
        return mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"123\"}"))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly("refresh_token", true))
                .andExpect(cookie().path("refresh_token", "/auth"))
                .andReturn().getResponse();
    }
}
