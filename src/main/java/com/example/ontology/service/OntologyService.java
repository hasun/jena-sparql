package com.example.ontology.service;

import com.example.ontology.model.OntologyUploadResult;
import com.example.ontology.model.SparqlResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.jena.query.*;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RDFLanguages;
import org.apache.jena.update.UpdateAction;
import org.apache.jena.update.UpdateFactory;
import org.apache.jena.update.UpdateRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Apache Jena 를 이용한 온톨로지 저장·조회 서비스
 *
 * <ul>
 *   <li>saveTtl()       – TTL 문자열 또는 스트림을 Dataset 기본 모델에 저장</li>
 *   <li>executeSelect() – SPARQL SELECT 질의 실행 후 {@link SparqlResult} 반환</li>
 *   <li>executeAsk()    – SPARQL ASK 질의 실행</li>
 *   <li>executeUpdate() – SPARQL UPDATE(INSERT/DELETE) 실행</li>
 *   <li>exportTurtle()  – 현재 모델을 Turtle 문자열로 직렬화</li>
 *   <li>clearModel()    – 모델의 모든 트리플 삭제</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OntologyService {

    private final Dataset dataset;

    @Value("${jena.ontology.base-uri:http://example.org/ontology#}")
    private String baseUri;

    // ──────────────────────────────────────────────────────────
    //  TTL 저장
    // ──────────────────────────────────────────────────────────

    /**
     * TTL 형식 문자열을 파싱해 Dataset 기본 모델에 추가합니다.
     *
     * @param ttlContent TTL 형식의 RDF 데이터
     * @param replace    true 이면 기존 모델을 초기화 후 저장, false 이면 병합
     */
    public OntologyUploadResult saveTtlContent(String ttlContent, boolean replace) {
        InputStream is = new ByteArrayInputStream(ttlContent.getBytes(StandardCharsets.UTF_8));
        return saveTtlStream(is, replace);
    }

    /**
     * TTL InputStream 을 Dataset 기본 모델에 저장합니다.
     */
    public OntologyUploadResult saveTtlStream(InputStream is, boolean replace) {
        dataset.begin(ReadWrite.WRITE);
        try {
            Model model = dataset.getDefaultModel();
            long before = model.size();

            if (replace) {
                model.removeAll();
            }

            RDFDataMgr.read(model, is, baseUri, RDFLanguages.TURTLE);
            long after = model.size();
            dataset.commit();

            log.info("[Jena] TTL 저장 완료 – 추가 트리플: {}, 총 트리플: {}", after - before, after);
            return OntologyUploadResult.builder()
                    .success(true)
                    .message("온톨로지가 성공적으로 저장되었습니다.")
                    .tripleCount(after)
                    .addedTriples(after - before)
                    .build();

        } catch (Exception e) {
            dataset.abort();
            log.error("[Jena] TTL 저장 실패", e);
            return OntologyUploadResult.builder()
                    .success(false)
                    .message("저장 실패: " + e.getMessage())
                    .build();
        }
    }

    // ──────────────────────────────────────────────────────────
    //  SPARQL SELECT
    // ──────────────────────────────────────────────────────────

    /**
     * SPARQL SELECT 질의를 실행하고 결과를 반환합니다.
     *
     * @param sparqlQuery SPARQL SELECT 쿼리 문자열
     */
    public SparqlResult executeSelect(String sparqlQuery) {
        dataset.begin(ReadWrite.READ);
        try {
            Query query = QueryFactory.create(sparqlQuery);
            List<String> variables = new ArrayList<>();
            List<Map<String, String>> bindings = new ArrayList<>();

            try (QueryExecution qe = QueryExecutionFactory.create(query, dataset)) {
                ResultSet rs = qe.execSelect();
                variables = rs.getResultVars();

                while (rs.hasNext()) {
                    QuerySolution sol = rs.nextSolution();
                    Map<String, String> row = new LinkedHashMap<>();
                    for (String var : variables) {
                        RDFNode node = sol.get(var);
                        row.put(var, node != null ? nodeToString(node) : "");
                    }
                    bindings.add(row);
                }
            }

            dataset.end();
            log.info("[Jena] SELECT 실행 – 결과 {}건", bindings.size());

            return SparqlResult.builder()
                    .variables(variables)
                    .bindings(bindings)
                    .totalCount(bindings.size())
                    .executedQuery(sparqlQuery)
                    .build();

        } catch (Exception e) {
            dataset.end();
            log.error("[Jena] SELECT 실패: {}", sparqlQuery, e);
            throw new RuntimeException("SPARQL 질의 실패: " + e.getMessage(), e);
        }
    }

    // ──────────────────────────────────────────────────────────
    //  SPARQL ASK
    // ──────────────────────────────────────────────────────────

    public boolean executeAsk(String sparqlQuery) {
        dataset.begin(ReadWrite.READ);
        try {
            Query query = QueryFactory.create(sparqlQuery);
            boolean result;
            try (QueryExecution qe = QueryExecutionFactory.create(query, dataset)) {
                result = qe.execAsk();
            }
            dataset.end();
            return result;
        } catch (Exception e) {
            dataset.end();
            throw new RuntimeException("SPARQL ASK 실패: " + e.getMessage(), e);
        }
    }

    // ──────────────────────────────────────────────────────────
    //  SPARQL UPDATE (INSERT / DELETE)
    // ──────────────────────────────────────────────────────────

    public void executeUpdate(String sparqlUpdate) {
        dataset.begin(ReadWrite.WRITE);
        try {
            UpdateRequest request = UpdateFactory.create(sparqlUpdate);
            UpdateAction.execute(request, dataset);
            dataset.commit();
            log.info("[Jena] SPARQL UPDATE 실행 완료");
        } catch (Exception e) {
            dataset.abort();
            log.error("[Jena] SPARQL UPDATE 실패", e);
            throw new RuntimeException("SPARQL UPDATE 실패: " + e.getMessage(), e);
        }
    }

    // ──────────────────────────────────────────────────────────
    //  유틸리티
    // ──────────────────────────────────────────────────────────

    /** 현재 기본 모델을 Turtle 직렬화 문자열로 반환합니다. */
    public String exportTurtle() {
        dataset.begin(ReadWrite.READ);
        try {
            StringWriter sw = new StringWriter();
            dataset.getDefaultModel().write(sw, "TURTLE");
            dataset.end();
            return sw.toString();
        } catch (Exception e) {
            dataset.end();
            throw new RuntimeException("Turtle 직렬화 실패", e);
        }
    }

    /** 기본 모델의 총 트리플 수를 반환합니다. */
    public long getTripleCount() {
        dataset.begin(ReadWrite.READ);
        try {
            long count = dataset.getDefaultModel().size();
            dataset.end();
            return count;
        } catch (Exception e) {
            dataset.end();
            throw e;
        }
    }

    /** 기본 모델의 모든 트리플을 삭제합니다. */
    public void clearModel() {
        dataset.begin(ReadWrite.WRITE);
        try {
            dataset.getDefaultModel().removeAll();
            dataset.commit();
            log.info("[Jena] 모델 초기화 완료");
        } catch (Exception e) {
            dataset.abort();
            throw new RuntimeException("모델 초기화 실패", e);
        }
    }

    // ──────────────────────────────────────────────────────────
    //  내부 헬퍼
    // ──────────────────────────────────────────────────────────

    private String nodeToString(RDFNode node) {
        if (node.isLiteral()) {
            return node.asLiteral().getString();
        } else if (node.isURIResource()) {
            return node.asResource().getURI();
        } else {
            return node.toString();
        }
    }
}
