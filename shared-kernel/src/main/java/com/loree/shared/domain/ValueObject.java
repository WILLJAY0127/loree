package com.loree.shared.domain;

/**
 * 值对象（Value Object）标记接口。
 *
 * <p>实现本接口的类型必须满足：
 * <ul>
 *   <li>不可变（推荐 {@code record} 或 {@code final class} + final 字段）</li>
 *   <li>由自身属性值决定相等性（{@code equals} / {@code hashCode} 基于全部字段）</li>
 *   <li>自校验：构造时验证所有不变量，非法输入抛出异常</li>
 * </ul>
 */
public interface ValueObject {
}
