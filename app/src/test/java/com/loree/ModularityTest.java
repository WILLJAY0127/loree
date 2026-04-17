package com.loree;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Spring Modulith 模块治理测试。
 *
 * <ol>
 *   <li>{@link #verifyModularity()} —— 强制校验：
 *     <ul>
 *       <li>模块之间不能循环依赖</li>
 *       <li>模块不能访问其他模块的内部包（只能通过公开的 {@code api} 包或事件）</li>
 *       <li>包嵌套不能破坏模块边界</li>
 *     </ul>
 *   </li>
 *   <li>{@link #writeDocumentation()} —— 生成 PlantUML 模块图至 {@code target/spring-modulith-docs}，
 *     本地本地运行后可导入 IDEA 或 VS Code PlantUML 插件可视化。</li>
 * </ol>
 *
 * <p>不需要 Spring 上下文启动，纯静态分析，毫秒级完成。
 */
class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(LoreeApplication.class);

    @Test
    void verifyModularity() {
        modules.verify();
    }

    @Test
    void writeDocumentation() {
        new Documenter(modules)
                .writeModulesAsPlantUml()
                .writeIndividualModulesAsPlantUml();
    }
}
