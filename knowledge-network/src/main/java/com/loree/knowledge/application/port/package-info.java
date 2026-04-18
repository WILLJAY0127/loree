/**
 * M2 对外端口（供其他 BC 以依赖倒置方式访问只读能力）。
 *
 * <p>{@code knowledge-read-port} 与 {@code knowledge-events} 分离，
 * 避免 ReviewScheduling 直接依赖 infrastructure 投影实现。
 */
@org.springframework.modulith.NamedInterface("knowledge-read-port")
package com.loree.knowledge.application.port;
