package com.smartdairy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "government_schemes")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GovernmentScheme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 30)
    private String category;

    @Column(name = "title_en", nullable = false, length = 200)
    private String titleEn;

    @Column(name = "title_mr", nullable = false, length = 200)
    private String titleMr;

    @Column(name = "summary_en", nullable = false, length = 500)
    private String summaryEn;

    @Column(name = "summary_mr", nullable = false, length = 500)
    private String summaryMr;

    @Column(name = "benefit_en", nullable = false, length = 255)
    private String benefitEn;

    @Column(name = "benefit_mr", nullable = false, length = 255)
    private String benefitMr;

    @Column(name = "required_docs_en", nullable = false, length = 600)
    private String requiredDocsEn;

    @Column(name = "required_docs_mr", nullable = false, length = 600)
    private String requiredDocsMr;

    @Column(name = "portal_name", nullable = false, length = 80)
    private String portalName;

    @Column(name = "official_url", nullable = false, length = 300)
    private String officialUrl;

    @Column(length = 400)
    private String keywords;

    @Column(nullable = false, columnDefinition = "BOOLEAN DEFAULT TRUE")
    @Builder.Default
    private Boolean active = true;
}
