package com.lrk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 课程11：Milvus 向量库。
 *
 * <p>启动前需要本地 Milvus 可用（默认 localhost:19530），模块目录下的 docker-compose.yml
 * 可一键启动 etcd + MinIO + Milvus standalone。</p>
 */
@SpringBootApplication
public class MilvusApplication {

    public static void main(String[] args) {
        SpringApplication.run(MilvusApplication.class, args);
    }
}
