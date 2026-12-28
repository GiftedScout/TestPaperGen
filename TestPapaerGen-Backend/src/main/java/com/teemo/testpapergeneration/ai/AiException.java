package com.teemo.testpapergeneration.ai;

/**
 * AI 解析模块统一异常。
 * 调用方（Controller）捕获后转换为友好提示返回前端，不影响原有组卷主流程。
 * <p>
 * category 用于把失败原因翻译成可区分的结论（密钥无效、地址不可达、限流等），
 * 见任务包 B 的 B-5 验收项。
 */
public class AiException extends Exception {

    /** 失败分类 */
    public enum Category {
        /** 参数或配置问题（未填密钥、地址格式错等） */
        CONFIG,
        /** 鉴权失败（401/403） */
        AUTH,
        /** 地址或模型不存在（404） */
        NOT_FOUND,
        /** 限流或额度不足（429） */
        RATE_LIMIT,
        /** 服务端异常（5xx） */
        SERVER,
        /** 网络不可达、DNS、连接被拒 */
        NETWORK,
        /** 读超时 */
        TIMEOUT,
        /** 返回内容为空或格式不符 */
        EMPTY,
        /** 其他 */
        UNKNOWN
    }

    private final Category category;

    public AiException(String message) {
        this(Category.UNKNOWN, message, null);
    }

    public AiException(String message, Throwable cause) {
        this(Category.UNKNOWN, message, cause);
    }

    public AiException(Category category, String message) {
        this(category, message, null);
    }

    public AiException(Category category, String message, Throwable cause) {
        super(message, cause);
        this.category = category == null ? Category.UNKNOWN : category;
    }

    public Category getCategory() {
        return category;
    }

    /** 可执行建议，供验证结果页展示 */
    public String getSuggestion() {
        switch (category) {
            case CONFIG:
                return "检查接口地址、模型名与密钥是否填写完整";
            case AUTH:
                return "密钥无效或无权限：确认 Key 未过期、未复制多余空格，且与接口地址属于同一服务商";
            case NOT_FOUND:
                return "地址或模型不存在：确认 baseUrl 含版本段（如 /v1），模型名在该服务商下可用";
            case RATE_LIMIT:
                return "请求被限流或额度不足：降低调用频率，或检查账户余额与并发限制";
            case SERVER:
                return "模型服务端异常：稍后重试；持续失败请联系服务商";
            case NETWORK:
                return "地址不可达：确认网络连通、代理设置正确、地址端口可访问";
            case TIMEOUT:
                return "请求超时：确认网络质量，或适当增大超时时间";
            case EMPTY:
                return "模型返回为空：更换模型或稍后重试";
            default:
                return "查看错误详情后重试";
        }
    }
}
