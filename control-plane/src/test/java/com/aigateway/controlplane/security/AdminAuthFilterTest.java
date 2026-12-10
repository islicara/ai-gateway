package com.aigateway.controlplane.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminAuthFilterTest {

    private static final String TOKEN = "adm_test_token_value";
    private static final String HASH = ApiKeyGenerator.hash(TOKEN);
    private static final String OTHER_HASH = ApiKeyGenerator.hash("some_other_token");

    private static AdminAuthFilter filter(boolean enabled, String... hashes) {
        return new AdminAuthFilter(new AdminAuthProperties(enabled, List.of(hashes)));
    }

    private static MockHttpServletResponse call(AdminAuthFilter filter, String path, String authorization,
                                                AtomicBoolean reached) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (servletRequest, servletResponse) -> reached.set(true));
        return response;
    }

    @Test
    void aMissingTokenIsRejected() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();

        MockHttpServletResponse response = call(filter(true, HASH), "/admin/clients", null, reached);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
        assertThat(response.getContentAsString()).contains("unauthorized");
        assertThat(reached).isFalse();
    }

    @Test
    void aWrongTokenIsRejected() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();

        MockHttpServletResponse response = call(filter(true, HASH), "/admin/clients", "Bearer wrong", reached);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(reached).isFalse();
    }

    @Test
    void theCorrectTokenPasses() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();

        MockHttpServletResponse response = call(filter(true, HASH), "/admin/clients", "Bearer " + TOKEN, reached);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(reached).isTrue();
    }

    @Test
    void theSchemeIsCaseInsensitive() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();

        call(filter(true, HASH), "/admin/clients", "bearer " + TOKEN, reached);

        assertThat(reached).isTrue();
    }

    @Test
    void otherSchemesAreRejected() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();

        MockHttpServletResponse response = call(filter(true, HASH), "/admin/clients", "Basic " + TOKEN, reached);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(reached).isFalse();
    }

    @Test
    void rotationAcceptsAnyConfiguredHash() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();

        call(filter(true, OTHER_HASH, HASH), "/admin/clients", "Bearer " + TOKEN, reached);

        assertThat(reached).isTrue();
    }

    @Test
    void theAdminRootAndEverythingBelowItAreProtectedButOtherPathsAreNot() throws Exception {
        AtomicBoolean adminRoot = new AtomicBoolean();
        AtomicBoolean actuator = new AtomicBoolean();

        MockHttpServletResponse rootResponse = call(filter(true, HASH), "/admin", null, adminRoot);
        call(filter(true, HASH), "/actuator/health", null, actuator);

        assertThat(rootResponse.getStatus()).isEqualTo(401);
        assertThat(adminRoot).isFalse();
        assertThat(actuator).isTrue();
    }

    @Test
    void aDisabledFilterPassesEverything() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();

        call(filter(false), "/admin/clients", null, reached);

        assertThat(reached).isTrue();
    }

    @Test
    void refusesToStartWithoutAHashWhenEnabled() {
        assertThatThrownBy(() -> filter(true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("admin.auth.hashes");
    }
}
