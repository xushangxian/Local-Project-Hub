package com.localprojecthub.model;

/**
 * 所有持久化实体的基类，映射各业务表共有的主键字段。
 * 主键由 SQLite 自动生成（INTEGER PRIMARY KEY AUTOINCREMENT）。
 */
public abstract class BaseEntity {

    protected long id;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    /** 是否为数据库已持久化的实体（id > 0）。 */
    public boolean isPersisted() {
        return id > 0;
    }
}
