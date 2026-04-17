package com.loree.shared.domain;

/**
 * 领域异常基类。
 *
 * <p>所有违反领域不变量 / 业务规则的异常应继承本类。基础设施层可通过全局异常处理器
 * 捕获此类异常并转换为对应的 HTTP 错误码。
 */
public abstract class DomainException extends RuntimeException {

    protected DomainException(String message) {
        super(message);
    }

    protected DomainException(String message, Throwable cause) {
        super(message, cause);
    }
}
