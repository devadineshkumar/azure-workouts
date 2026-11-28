package org.example.filestorage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import java.time.Instant;
import java.util.List;

import com.azure.storage.file.share.models.ShareFileItem;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = "app.credentials-file=src/test/resources/test-credentials")
@AutoConfigureMockMvc
class SecurityAndWebTest {
    @Autowired MockMvc mvc;
    @MockitoBean AzureFiles azureFiles;

    @Test
    void requiresLoginAndCsrf() throws Exception {
        mvc.perform(get("/files")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("http://localhost/login"));
        mvc.perform(post("/login").param("username", "test-user").param("password", "test-password"))
                .andExpect(status().isForbidden());
    }

    @Test
    void credentialsAndAbsoluteExpirationAreEnforced() throws Exception {
        mvc.perform(post("/login").with(csrf()).param("username", "test-user").param("password", "wrong"))
                .andExpect(redirectedUrl("/login?error"));
        MvcResult result = mvc.perform(post("/login").with(csrf()).param("username", "test-user").param("password", "test-password"))
                .andExpect(redirectedUrl("/")).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mvc.perform(get("/files").session(session)).andExpect(status().isOk());
        session.setAttribute(SecurityConfig.class.getName() + ".loginTime", Instant.now().minusSeconds(901));
        mvc.perform(get("/files").session(session)).andExpect(redirectedUrl("/login?expired"));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void logoutRequiresCsrfAndInvalidatesSession() throws Exception {
        MvcResult result = mvc.perform(post("/login").with(csrf()).param("username", "test-user").param("password", "test-password")).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void rejectsPathTraversal() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> AzureFiles.validPath("../other"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> AzureFiles.validPath("a\\b"));
        assertThat(AzureFiles.validPath("folder/subfolder")).isEqualTo("folder/subfolder");
    }

    @Test
    void rendersDashboardAndAcceptsActivity() throws Exception {
        MvcResult result = mvc.perform(post("/login").with(csrf()).param("username", "test-user").param("password", "test-password")).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get("/").session(session)).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("test-user")));
        mvc.perform(post("/activity").session(session).with(csrf())).andExpect(status().isNoContent());
    }

    @Test
    void searchesAndUploadsMultipleFiles() throws Exception {
        MvcResult result = mvc.perform(post("/login").with(csrf()).param("username", "test-user").param("password", "test-password")).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        org.mockito.Mockito.when(azureFiles.list("", "report")).thenReturn(List.of(new ShareFileItem("report.txt", false, 10L)));
        mvc.perform(get("/files").session(session).param("q", "report"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("report.txt")));
        MockMultipartFile first = new MockMultipartFile("files", "one.txt", "text/plain", new byte[]{1});
        MockMultipartFile second = new MockMultipartFile("files", "two.txt", "text/plain", new byte[]{2});
        mvc.perform(multipart("/upload").file(first).file(second).session(session).with(csrf()))
                .andExpect(status().is3xxRedirection());
        org.mockito.Mockito.verify(azureFiles).upload("", first);
        org.mockito.Mockito.verify(azureFiles).upload("", second);
    }
}
