package com.teemo.testpapergeneration.ai;

/**
 * AI 配置持久化异常。
 * 磁盘只读、权限不足、密钥不可用等场景必须显式报错，不允许「看起来保存成功」。
 */
public class AiConfigStoreException extends Exception {

    public AiConfigStoreException(String message) {
        super(message);
    }

    public AiConfigStoreException(String message, Throwable cause) {
        super(message, cause);
    }
}
