package com.teemo.testpapergeneration.controller;

import com.alibaba.fastjson.JSONObject;
import com.teemo.testpapergeneration.entity.User;
import com.teemo.testpapergeneration.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

/**
 * 遗留账号管理接口（全部用户、删除用户、审核申请）必须仅管理员可用。
 */
class LoginAdminGuardTest {

    private UserMapper userMapper;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        LoginController controller = new LoginController();
        controller.userMapper = userMapper;
        mvc = standaloneSetup(controller).build();
    }

    private JSONObject call(MockHttpServletRequestBuilder request) throws Exception {
        String body = mvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JSONObject.parseObject(body);
    }

    @Test
    void nonAdminCannotUseAccountManagement() throws Exception {
        assertEquals(403, call(get("/getApplyUser").sessionAttr("user_role", "teacher")).getIntValue("code"));
        assertEquals(403, call(get("/getAllUser").sessionAttr("user_role", "teacher")).getIntValue("code"));
        assertEquals(403, call(get("/deleteUser").param("username", "victim").sessionAttr("user_role", "teacher")).getIntValue("code"));
        assertEquals(403, call(get("/passApply").param("username", "victim").sessionAttr("user_role", "user")).getIntValue("code"));
        assertEquals(403, call(get("/deleteApply").param("username", "victim").sessionAttr("user_role", "user")).getIntValue("code"));

        verify(userMapper, never()).getApplyUser();
        verify(userMapper, never()).getAllUser();
        verify(userMapper, never()).deleteUser(anyString());
        verify(userMapper, never()).passApply(anyString());
        verify(userMapper, never()).deleteApply(anyString());
    }

    @Test
    void adminCanUseAccountManagement() throws Exception {
        when(userMapper.getAllUser()).thenReturn(Collections.singletonList(new User()));
        when(userMapper.deleteUser("victim")).thenReturn(1);
        when(userMapper.passApply("victim")).thenReturn(1);
        when(userMapper.deleteApply("victim")).thenReturn(1);

        assertEquals(200, call(get("/getAllUser").sessionAttr("user_role", "admin")).getIntValue("code"));
        assertEquals(200, call(get("/deleteUser").param("username", "victim").sessionAttr("user_role", "admin")).getIntValue("code"));
        assertEquals(200, call(get("/passApply").param("username", "victim").sessionAttr("user_role", "admin")).getIntValue("code"));
        assertEquals(200, call(get("/deleteApply").param("username", "victim").sessionAttr("user_role", "admin")).getIntValue("code"));

        verify(userMapper).getAllUser();
        verify(userMapper).deleteUser("victim");
        verify(userMapper).passApply("victim");
        verify(userMapper).deleteApply("victim");
    }
}
