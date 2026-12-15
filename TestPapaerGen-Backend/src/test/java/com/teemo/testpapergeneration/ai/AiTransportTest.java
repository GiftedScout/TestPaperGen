package com.teemo.testpapergeneration.ai;
import com.alibaba.fastjson.JSONObject;
import com.sun.net.httpserver.HttpServer;
import com.teemo.testpapergeneration.entity.QuestionBank;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
class AiTransportTest {
    @Test void previewAndTransportUseIdenticalPromptAndUpdatedParameters() throws Exception {
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicReference<JSONObject> sent=new AtomicReference<>();
        server.createContext("/v1/chat/completions", exchange -> {
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream(); byte[] b=new byte[1024]; int n;
            while((n=exchange.getRequestBody().read(b))!=-1) bytes.write(b,0,n);
            sent.set(JSONObject.parseObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8)));
            byte[] reply="{\"choices\":[{\"message\":{\"content\":\"analysis\"}}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json"); exchange.sendResponseHeaders(200,reply.length);
            exchange.getResponseBody().write(reply); exchange.close();
        });server.start();
        try {
            AiConfig config=new AiConfig(); config.setApiKey("test-only");config.setBaseUrl("http://127.0.0.1:"+server.getAddress().getPort()+"/v1");
            OpenAiCompatibleClient client=new OpenAiCompatibleClient(config);
            config.setSystemPrompt("system changed");config.setPromptTemplate("{topic}:{answer}");config.setTemperature(0.7);config.setMaxTokens(12);
            QuestionBank q=new QuestionBank();q.setTopic("question {answer}");q.setAnswer("answer");
            assertEquals("analysis",client.generateAnalysis(q));
            assertEquals(AiSettingsSchema.prompt(config.getPromptTemplate(),q),sent.get().getJSONArray("messages").getJSONObject(1).getString("content"));
            assertEquals("system changed",sent.get().getJSONArray("messages").getJSONObject(0).getString("content"));
            assertEquals(12,sent.get().getIntValue("max_tokens"));assertEquals(0.7,sent.get().getDoubleValue("temperature"));
        } finally {server.stop(0);}
    }
    @Test void errorsDistinguishStatusWithoutEchoingCredential() throws Exception {
        for(int code:new int[]{401,403,404,429,500}) {
            HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            server.createContext("/chat/completions",e->{byte[] body="secret-echo".getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(code,body.length);e.getResponseBody().write(body);e.close();});server.start();
            try {
                AiException ex=assertThrows(AiException.class,()->new OpenAiCompatibleClient(new AiConfig()).ping("http://127.0.0.1:"+server.getAddress().getPort(),"secret-echo","test"));
                assertTrue(ex.getMessage().contains("HTTP "+code));assertFalse(ex.getMessage().contains("secret-echo"));
            } finally {server.stop(0);}
        }
    }
}
