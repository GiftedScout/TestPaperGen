package com.teemo.testpapergeneration.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * 一条 AI 配置变更记录（不含密钥明文，密钥只记「已更换」）。
 */
public class AiChangeRecord {

    /** 变更时间 yyyy-MM-dd HH:mm:ss */
    private String time;

    /** 操作者用户名 */
    private String operator;

    /** 动作：update / reset / reset-all */
    private String action;

    /** 逐项变化 */
    private List<Item> changes = new ArrayList<Item>();

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getOperator() {
        return operator;
    }

    public void setOperator(String operator) {
        this.operator = operator;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public List<Item> getChanges() {
        return changes;
    }

    public void setChanges(List<Item> changes) {
        this.changes = changes;
    }

    /** 单项变化；密钥字段的 oldValue/newValue 固定为「未配置 / 已更换」 */
    public static class Item {
        private String key;
        private String label;
        private String oldValue;
        private String newValue;

        public Item() {
        }

        public Item(String key, String label, String oldValue, String newValue) {
            this.key = key;
            this.label = label;
            this.oldValue = oldValue;
            this.newValue = newValue;
        }

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public String getOldValue() {
            return oldValue;
        }

        public void setOldValue(String oldValue) {
            this.oldValue = oldValue;
        }

        public String getNewValue() {
            return newValue;
        }

        public void setNewValue(String newValue) {
            this.newValue = newValue;
        }
    }
}
