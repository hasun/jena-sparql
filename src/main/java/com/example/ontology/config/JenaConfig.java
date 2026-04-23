package com.example.ontology.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.jena.query.Dataset;
import org.apache.jena.query.DatasetFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RDFLanguages;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.io.IOException;
import java.io.InputStream;

@Slf4j
@Configuration
public class JenaConfig {

    @Value("${jena.ontology.init-file:classpath:ontology/sample.ttl}")
    private String initFilePath;

    private final ResourceLoader resourceLoader;

    public JenaConfig(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Bean
    public Dataset jenaDataset() throws IOException {
        // 인-메모리 Dataset 생성 (트랜잭션 지원)
        Dataset dataset = DatasetFactory.createTxnMem();
        log.info("[Jena] 인-메모리 Dataset 생성");

        // TTL 파싱 → 트랜잭션 없이 기본 모델에 직접 로드
        Resource resource = resourceLoader.getResource(initFilePath);
        if (resource.exists()) {
            Model defaultModel = dataset.getDefaultModel();
            try (InputStream is = resource.getInputStream()) {
                RDFDataMgr.read(defaultModel, is, null, RDFLanguages.TURTLE);
            }
            log.info("[Jena] TTL 로드 완료: {} 트리플", defaultModel.size());
        } else {
            log.warn("[Jena] TTL 파일 없음: {}", initFilePath);
        }

        return dataset;
    }
}