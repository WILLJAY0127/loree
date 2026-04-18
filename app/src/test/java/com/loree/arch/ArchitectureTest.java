package com.loree.arch;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 六边形架构分层校验（对齐技术架构设计文档 §S7.3）。
 *
 * <p>ArchUnit 扫描 {@code com.loree} 下所有生产代码（排除测试），验证以下契约：
 *
 * <ol>
 *   <li><b>领域层纯净</b>：{@code ..domain..} 包不得依赖 Spring、Jakarta、Jackson、
 *       应用层 {@code ..application..}、基础设施层 {@code ..infrastructure..} 或 {@code ..infra..}、
 *       Web 层 {@code ..web..} / {@code ..api..}。</li>
 *   <li><b>CQRS / 事件溯源契约纯净</b>：{@code ..cqrs..} 与 {@code ..eventsourcing..}（shared-kernel
 *       接口层）同样不得依赖框架。</li>
 *   <li><b>依赖方向单向</b>：基础设施可依赖领域，反之禁止。</li>
 * </ol>
 *
 * <p>任何违反都在编译期测试失败，PR 无法通过。未来业务模块落地后
 * （com.loree.task.domain / com.loree.knowledge.domain 等），规则自动生效。
 */
@AnalyzeClasses(
        packages = "com.loree",
        importOptions = {ImportOption.DoNotIncludeTests.class}
)
class ArchitectureTest {

    // package-info 是模块元数据载体（例如 Spring Modulith 的 @NamedInterface 注解），
    // 它并非业务代码，所有 ..domain.. 规则统一豁免。
    private static final String PACKAGE_INFO = "package-info";

    @ArchTest
    static final ArchRule domain_should_not_depend_on_spring =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .and().haveSimpleNameNotEndingWith(PACKAGE_INFO)
                    .should().dependOnClassesThat().resideInAnyPackage("org.springframework..")
                    .because("领域层必须框架中立，不得引用 Spring 注解或类型（package-info 除外）");

    @ArchTest
    static final ArchRule domain_should_not_depend_on_jakarta =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .and().haveSimpleNameNotEndingWith(PACKAGE_INFO)
                    .should().dependOnClassesThat().resideInAnyPackage("jakarta..")
                    .because("领域层不得依赖 Servlet / Persistence / Validation 等 Jakarta EE 规范");

    @ArchTest
    static final ArchRule domain_should_not_depend_on_jackson =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .and().haveSimpleNameNotEndingWith(PACKAGE_INFO)
                    .should().dependOnClassesThat().resideInAnyPackage("com.fasterxml.jackson..")
                    .because("领域层不应知晓序列化细节，JSON 序列化属于基础设施适配器");

    @ArchTest
    static final ArchRule domain_should_not_depend_on_application =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .and().haveSimpleNameNotEndingWith(PACKAGE_INFO)
                    .should().dependOnClassesThat().resideInAPackage("..application..")
                    .because("依赖倒置：领域定义端口，应用层组装用例");

    @ArchTest
    static final ArchRule domain_should_not_depend_on_infrastructure =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .and().haveSimpleNameNotEndingWith(PACKAGE_INFO)
                    .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..", "..infra..")
                    .because("基础设施实现领域端口，反向依赖会破坏六边形");

    @ArchTest
    static final ArchRule domain_should_not_depend_on_web =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .and().haveSimpleNameNotEndingWith(PACKAGE_INFO)
                    .should().dependOnClassesThat().resideInAnyPackage("..web..", "..api..", "..controller..")
                    .because("Web / API 层是入站适配器，领域层不应感知 HTTP");

    @ArchTest
    static final ArchRule cqrs_contracts_should_not_depend_on_spring =
            noClasses()
                    .that().resideInAPackage("..cqrs..")
                    .should().dependOnClassesThat().resideInAnyPackage("org.springframework..")
                    .because("Command / Query / Handler 接口属于共享内核契约，不绑定框架");

    @ArchTest
    static final ArchRule eventsourcing_port_should_not_depend_on_spring =
            noClasses()
                    .that().resideInAPackage("com.loree.shared.eventsourcing..")
                    .should().dependOnClassesThat().resideInAnyPackage("org.springframework..")
                    .because("EventStore 是六边形端口，实现在 infrastructure-common 侧");

    @ArchTest
    static final ArchRule security_contracts_should_not_depend_on_spring =
            noClasses()
                    .that().resideInAPackage("com.loree.shared.security..")
                    .should().dependOnClassesThat().resideInAnyPackage("org.springframework..")
                    .because("Role / RequireRole / RoleContextHolder 为中立契约，Spring AOP 实现在 infra 层");
}
