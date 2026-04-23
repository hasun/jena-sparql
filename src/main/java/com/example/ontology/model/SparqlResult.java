package com.example.ontology.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/** SPARQL SELECT 질의 결과를 담는 공통 응답 DTO */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SparqlResult {

    /** 결과 변수(컬럼) 목록 */
    private List<String> variables;

    /** 각 Row 를 변수명 → 값 맵으로 표현한 리스트 */
    private List<Map<String, String>> bindings;

    /** 총 결과 수 */
    private int totalCount;

    /** 실행된 SPARQL 쿼리 (디버그용) */
    private String executedQuery;
}
