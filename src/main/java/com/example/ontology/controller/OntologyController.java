package com.example.ontology.controller;

import com.example.ontology.model.OntologyUploadResult;
import com.example.ontology.model.SparqlResult;
import com.example.ontology.service.OntologyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

/**
 * 온톨로지 저장 및 SPARQL 질의 REST API
 *
 * <pre>
 * POST   /api/ontology/upload          – TTL 파일 업로드 (multipart)
 * POST   /api/ontology/load            – TTL 문자열 직접 저장
 * GET    /api/ontology/export          – 현재 모델을 Turtle 형식으로 내보내기
 * GET    /api/ontology/count           – 총 트리플 수 조회
 * DELETE /api/ontology/clear           – 모델 초기화
 *
 * POST   /api/sparql/select            – SPARQL SELECT 실행 (body: query 문자열)
 * POST   /api/sparql/ask               – SPARQL ASK 실행
 * POST   /api/sparql/update            – SPARQL UPDATE(INSERT/DELETE) 실행
 *
 * GET    /api/sparql/persons           – 모든 Person 조회 (빌트인 예시)
 * GET    /api/sparql/employees         – 모든 Employee + 소속 조직 조회
 * GET    /api/sparql/person/{name}     – 이름으로 Person 검색
 * </pre>
 */
@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OntologyController {

    private final OntologyService ontologyService;

    // ──────────────────────────────────────────────────────────
    //  온톨로지 관리 엔드포인트
    // ──────────────────────────────────────────────────────────

    /**
     * TTL 파일을 multipart 업로드로 저장합니다.
     * replace=true (기본값) 이면 기존 모델을 초기화 후 저장합니다.
     */
    @PostMapping(value = "/ontology/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<OntologyUploadResult> uploadTtlFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "replace", defaultValue = "false") boolean replace) throws IOException {

        log.info("[API] TTL 파일 업로드: {}, replace={}", file.getOriginalFilename(), replace);
        OntologyUploadResult result = ontologyService.saveTtlStream(file.getInputStream(), replace);
        return result.isSuccess()
                ? ResponseEntity.ok(result)
                : ResponseEntity.badRequest().body(result);
    }

    /**
     * TTL 내용을 요청 본문(plain text)으로 받아 저장합니다.
     */
    @PostMapping(value = "/ontology/load", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<OntologyUploadResult> loadTtlContent(
            @RequestBody String ttlContent,
            @RequestParam(value = "replace", defaultValue = "false") boolean replace) {

        log.info("[API] TTL 직접 저장 요청, replace={}", replace);
        OntologyUploadResult result = ontologyService.saveTtlContent(ttlContent, replace);
        return result.isSuccess()
                ? ResponseEntity.ok(result)
                : ResponseEntity.badRequest().body(result);
    }

    /**
     * 현재 모델을 Turtle 형식으로 반환합니다.
     */
    @GetMapping(value = "/ontology/export", produces = "text/turtle;charset=UTF-8")
    public ResponseEntity<String> exportTurtle() {
        return ResponseEntity.ok(ontologyService.exportTurtle());
    }

    /**
     * 현재 저장된 트리플 수를 반환합니다.
     */
    @GetMapping("/ontology/count")
    public ResponseEntity<Map<String, Long>> getTripleCount() {
        return ResponseEntity.ok(Map.of("tripleCount", ontologyService.getTripleCount()));
    }

    /**
     * 모델의 모든 트리플을 삭제합니다.
     */
    @DeleteMapping("/ontology/clear")
    public ResponseEntity<Map<String, String>> clearModel() {
        ontologyService.clearModel();
        return ResponseEntity.ok(Map.of("message", "모델이 초기화되었습니다."));
    }

    // ──────────────────────────────────────────────────────────
    //  SPARQL 질의 엔드포인트
    // ──────────────────────────────────────────────────────────

    /**
     * SPARQL SELECT 쿼리를 실행합니다.
     * 요청 본문에 SPARQL 쿼리 문자열을 plain text 로 전달합니다.
     *
     * <pre>
     * POST /api/sparql/select
     * Content-Type: text/plain
     *
     * SELECT ?s ?p ?o WHERE { ?s ?p ?o } LIMIT 10
     * </pre>
     */
    @PostMapping(value = "/sparql/select", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<SparqlResult> sparqlSelect(@RequestBody String query) {
        log.info("[API] SPARQL SELECT 실행");
        return ResponseEntity.ok(ontologyService.executeSelect(query));
    }

    /**
     * SPARQL ASK 쿼리를 실행합니다.
     */
    @PostMapping(value = "/sparql/ask", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<Map<String, Boolean>> sparqlAsk(@RequestBody String query) {
        log.info("[API] SPARQL ASK 실행");
        boolean result = ontologyService.executeAsk(query);
        return ResponseEntity.ok(Map.of("result", result));
    }

    /**
     * SPARQL UPDATE(INSERT DATA / DELETE DATA 등)를 실행합니다.
     */
    @PostMapping(value = "/sparql/update", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<Map<String, String>> sparqlUpdate(@RequestBody String updateQuery) {
        log.info("[API] SPARQL UPDATE 실행");
        ontologyService.executeUpdate(updateQuery);
        return ResponseEntity.ok(Map.of("message", "UPDATE 실행이 완료되었습니다."));
    }

    // ──────────────────────────────────────────────────────────
    //  빌트인 도메인 질의 엔드포인트 (예시)
    // ──────────────────────────────────────────────────────────

    /** 모든 Person 인스턴스(이름·나이·이메일)를 조회합니다. */
    @GetMapping("/sparql/persons")
    public ResponseEntity<SparqlResult> getAllPersons() {
        String query = """
                PREFIX ex: <http://example.org/ontology#>
                PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
                SELECT ?uri ?name ?age ?email
                WHERE {
                  ?uri rdf:type ex:Person .
                  OPTIONAL { ?uri ex:name  ?name  }
                  OPTIONAL { ?uri ex:age   ?age   }
                  OPTIONAL { ?uri ex:email ?email }
                }
                ORDER BY ?name
                """;
        return ResponseEntity.ok(ontologyService.executeSelect(query));
    }

    /** 모든 Employee 와 소속 조직, 부서를 조회합니다. */
    @GetMapping("/sparql/employees")
    public ResponseEntity<SparqlResult> getAllEmployees() {
        String query = """
                PREFIX ex: <http://example.org/ontology#>
                PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
                SELECT ?name ?age ?email ?department ?orgName
                WHERE {
                  ?emp rdf:type ex:Employee .
                  OPTIONAL { ?emp ex:name       ?name       }
                  OPTIONAL { ?emp ex:age        ?age        }
                  OPTIONAL { ?emp ex:email      ?email      }
                  OPTIONAL { ?emp ex:department ?department }
                  OPTIONAL {
                    ?emp ex:worksFor ?org .
                    ?org ex:orgName  ?orgName
                  }
                }
                ORDER BY ?name
                """;
        return ResponseEntity.ok(ontologyService.executeSelect(query));
    }

    /** 이름(부분 일치)으로 Person 을 검색합니다. */
    @GetMapping("/sparql/person/{name}")
    public ResponseEntity<SparqlResult> getPersonByName(@PathVariable String name) {
        String query = String.format("""
                PREFIX ex: <http://example.org/ontology#>
                PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
                SELECT ?uri ?name ?age ?email
                WHERE {
                  ?uri rdf:type ex:Person .
                  ?uri ex:name ?name .
                  FILTER(CONTAINS(?name, "%s"))
                  OPTIONAL { ?uri ex:age   ?age   }
                  OPTIONAL { ?uri ex:email ?email }
                }
                """, name);
        return ResponseEntity.ok(ontologyService.executeSelect(query));
    }

    /** 특정 부서 직원을 조회합니다. */
    @GetMapping("/sparql/employees/department/{dept}")
    public ResponseEntity<SparqlResult> getEmployeesByDept(@PathVariable String dept) {
        String query = String.format("""
                PREFIX ex: <http://example.org/ontology#>
                PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
                SELECT ?name ?email ?orgName
                WHERE {
                  ?emp rdf:type        ex:Employee ;
                       ex:department   "%s" ;
                       ex:name         ?name .
                  OPTIONAL { ?emp ex:email ?email }
                  OPTIONAL {
                    ?emp ex:worksFor ?org .
                    ?org ex:orgName  ?orgName
                  }
                }
                ORDER BY ?name
                """, dept);
        return ResponseEntity.ok(ontologyService.executeSelect(query));
    }
}
