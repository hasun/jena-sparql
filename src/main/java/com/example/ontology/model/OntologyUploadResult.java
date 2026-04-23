package com.example.ontology.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** TTL 파일 업로드/저장 결과 DTO */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OntologyUploadResult {

    private boolean success;
    private String message;

    /** 저장 후 총 트리플 수 */
    private long tripleCount;

    /** 추가된 트리플 수 */
    private long addedTriples;
}
