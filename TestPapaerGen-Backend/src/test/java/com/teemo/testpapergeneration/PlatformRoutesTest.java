package com.teemo.testpapergeneration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest
@AutoConfigureMockMvc
class PlatformRoutesTest {
 @Autowired MockMvc mvc;
 @Test void rootForwardsToFrontendWithoutLogin() throws Exception {mvc.perform(get("/")).andExpect(status().isFound()).andExpect(redirectedUrl("/index.html"));}
 @Test void anonymousConfigurationIsForbiddenInRealApplication() throws Exception {mvc.perform(get("/aiAnalysis/config")).andExpect(status().isForbidden());}
}
