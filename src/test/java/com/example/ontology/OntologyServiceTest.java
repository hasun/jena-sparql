package com.example.ontology;

import com.example.ontology.model.OntologyUploadResult;
import com.example.ontology.model.SparqlResult;
import com.example.ontology.service.OntologyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class OntologyServiceTest {

    @Autowired
    private OntologyService ontologyService;

    private static final String SAMPLE_TTL = """
            @prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .
            @prefix ex:  <http://example.org/ontology#> .
            @prefix xsd: <http://www.w3.org/2001/XMLSchema#> .

            ex:testPerson1 a ex:Person ;
                ex:name  "테스트사람" ;
                ex:age   99 ;
                ex:email "test@test.com" .
            """;

    @BeforeEach
    void setUp() {
        // 각 테스트 전 모델 초기화
        ontologyService.clearModel();
    }

    @Test
    @DisplayName("TTL 데이터를 저장하고 트리플 수를 확인한다")
    void saveTtlAndCheckCount() {
        OntologyUploadResult result = ontologyService.saveTtlContent(SAMPLE_TTL, false);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getTripleCount()).isGreaterThan(0);
        assertThat(ontologyService.getTripleCount()).isEqualTo(result.getTripleCount());
    }

    @Test
    @DisplayName("SPARQL SELECT 로 저장된 Person 을 조회한다")
    void sparqlSelectPerson() {
        ontologyService.saveTtlContent(SAMPLE_TTL, false);

        String query = """
                PREFIX ex: <http://example.org/ontology#>
                PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
                SELECT ?name ?age WHERE {
                  ?p rdf:type ex:Person ;
                     ex:name  ?name ;
                     ex:age   ?age .
                }
                """;

        SparqlResult result = ontologyService.executeSelect(query);
        assertThat(result.getTotalCount()).isEqualTo(1);
        assertThat(result.getBindings().get(0)).containsEntry("name", "테스트사람");
        assertThat(result.getBindings().get(0)).containsEntry("age", "99");
    }

    @Test
    @DisplayName("SPARQL ASK 로 Person 존재 여부를 확인한다")
    void sparqlAsk() {
        ontologyService.saveTtlContent(SAMPLE_TTL, false);

        String askQuery = """
                PREFIX ex: <http://example.org/ontology#>
                PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
                ASK { ?p rdf:type ex:Person }
                """;

        assertThat(ontologyService.executeAsk(askQuery)).isTrue();
    }

    @Test
    @DisplayName("SPARQL INSERT DATA 로 새 트리플을 추가한다")
    void sparqlUpdate() {
        long before = ontologyService.getTripleCount();

        String updateQuery = """
                PREFIX ex: <http://example.org/ontology#>
                PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
                PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>
                INSERT DATA {
                  ex:newPerson a ex:Person ;
                               ex:name "새사람" ;
                               ex:age  20 .
                }
                """;

        ontologyService.executeUpdate(updateQuery);
        assertThat(ontologyService.getTripleCount()).isGreaterThan(before);
    }

    @Test
    @DisplayName("replace=true 옵션으로 TTL 을 저장하면 기존 데이터가 교체된다")
    void replaceTtl() {
        ontologyService.saveTtlContent(SAMPLE_TTL, false);
        long after1 = ontologyService.getTripleCount();

        String newTtl = """
                @prefix ex: <http://example.org/ontology#> .
                @prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .
                ex:onlyOne a ex:Person ; ex:name "유일한사람" .
                """;
        ontologyService.saveTtlContent(newTtl, true);
        long after2 = ontologyService.getTripleCount();

        assertThat(after2).isLessThan(after1);
    }
}
