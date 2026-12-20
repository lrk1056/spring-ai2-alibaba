package com.lrk.config;

import io.agentscope.runtime.sandbox.manager.ManagerConfig;
import io.agentscope.runtime.sandbox.manager.SandboxService;
import io.agentscope.runtime.sandbox.manager.client.container.docker.DockerClientStarter;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientImpl;
import com.github.dockerjava.zerodep.ZerodepDockerHttpClient;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.List;

/**
 * 沙箱配置：创建并托管 SandboxService。
 *
 * SandboxService 通过 Docker 管理沙箱容器，预热容器池可减少首次工具调用的等待时间。 应用关闭时统一清理所有沙箱容器，避免残留。
 */
@Slf4j
@EnableScheduling
@Configuration
public class SandboxConfiguration {

    /** 运行时默认容器名前缀（ManagerConfig 默认 containerPrefixKey），孤儿容器据此识别 */
    private static final String ORPHAN_CONTAINER_PREFIX = "sandbox_container_";

    /** 持有实例引用，供 @PreDestroy 清理 */
    private SandboxService sandboxService;

    @Value("${sandbox.docker.host:unix:///var/run/docker.sock}")
    private String dockerHost;

    @Bean
    public SandboxService sandboxService() {
        log.info("初始化 SandboxService，dockerHost={}", dockerHost);
        try {
            String normalizedDockerHost = normalizeDockerHost(dockerHost);
            if (!normalizedDockerHost.equals(dockerHost)) {
                log.warn("Docker host 已规范化：{} -> {}", dockerHost, normalizedDockerHost);
            }

            // DockerClientStarter 负责建立 Docker 客户端连接
            DockerClientStarter dockerStarter = DockerClientStarter.builder().host(normalizedDockerHost).build();
            // ManagerConfig 配置
            ManagerConfig managerConfig = ManagerConfig.builder().clientStarter(dockerStarter).build();

            this.sandboxService = new SandboxService(managerConfig);
            this.sandboxService.start();

            // 进程被强杀时 @PreDestroy 不会执行，这里把遗留的孤儿沙箱容器扫掉
            sweepOrphanContainers();

            log.info("SandboxService 初始化成功（容器按会话惰性创建，会话空闲超时后自动回收）");
            return this.sandboxService;
        } catch (Exception e) {
            log.error("SandboxService 初始化失败，请确认 Docker 已启动并可访问", e);
            throw new RuntimeException("SandboxService 初始化失败，请确保 Docker 正在运行", e);
        }
    }

    /** 某些环境会配置成 unix:///var/run/docker.sock:2375，去掉多余的端口段 */
    private String normalizeDockerHost(String host) {
        if (host == null || host.isBlank()) {
            return host;
        }
        if (host.startsWith("unix://") && host.matches("unix://.+:\\d+$")) {
            return host.replaceAll(":\\d+$", "");
        }
        return host;
    }

    /**
     * 启动时清扫孤儿沙箱容器：进程被强杀（kill -9 / IDE 强制停止）会跳过一切 JVM 销毁回调，
     * 运行的沙箱容器会残留。这里用运行时传递依赖的 docker-java 按容器名前缀
     * 找到 sandbox_container_* 容器并强删（withForce(true) = 停止 + 删除）。
     *
     * 注意：本机只应运行一个本课程后端实例；若同时启动第二个实例，会把第一个实例正在使用的容器也清掉。
     */
    private void sweepOrphanContainers() {
        DefaultDockerClientConfig config = DefaultDockerClientConfig.createDefaultConfigBuilder().withDockerHost(normalizeDockerHost(dockerHost)).build();
        ZerodepDockerHttpClient httpClient = new ZerodepDockerHttpClient.Builder().dockerHost(config.getDockerHost()).sslConfig(config.getSSLConfig()).build();
        DockerClient docker = DockerClientImpl.getInstance(config, httpClient);
        try {
            List<Container> orphans = docker.listContainersCmd()
                    .withShowAll(true)
                    .withNameFilter(List.of(ORPHAN_CONTAINER_PREFIX))
                    .exec();
            if (orphans.isEmpty()) {
                log.info("未发现孤儿沙箱容器（{}*）", ORPHAN_CONTAINER_PREFIX);
                return;
            }
            for (Container container : orphans) {
                String name = container.getNames() != null && container.getNames().length > 0
                        ? container.getNames()[0].replaceFirst("^/", "")
                        : container.getId();
                log.warn("清扫上次运行残留的沙箱容器：{}（{}）", name, container.getId());
                docker.removeContainerCmd(container.getId()).withForce(true).exec();
            }
            log.info("孤儿沙箱容器清扫完成，共 {} 个", orphans.size());
        } catch (Exception e) {
            // 清扫失败不阻塞启动：容器残留只占资源，不影响本次会话（新会话会新建容器）
            log.warn("孤儿沙箱容器清扫失败（不影响启动）：{}", e.getMessage());
        } finally {
            try {
                docker.close();
            } catch (Exception ignore) {
                // 关闭清扫用的客户端失败可忽略
            }
        }
    }

    /** 应用关闭时清理所有沙箱容器（仅 JVM 优雅关闭时执行；强杀由启动清扫兑底） */
    @PreDestroy
    public void cleanup() {
        if (sandboxService != null) {
            log.info("清理 SandboxService...");
            try {
                sandboxService.cleanupAllSandboxes();
                log.info("SandboxService 清理完成");
            } catch (Exception e) {
                log.error("SandboxService 清理失败", e);
            }
        }
    }
}
