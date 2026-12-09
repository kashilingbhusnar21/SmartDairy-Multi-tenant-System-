package com.smartdairy.config;

import com.smartdairy.entity.GovernmentScheme;
import com.smartdairy.repository.GovernmentSchemeRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class GovernmentSchemeSeeder implements CommandLineRunner {

    private static final String CREATE_GOVERNMENT_SCHEMES_SQL = """
            CREATE TABLE IF NOT EXISTS government_schemes (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                code VARCHAR(40) NOT NULL UNIQUE,
                category VARCHAR(30) NOT NULL,
                title_en VARCHAR(200) NOT NULL,
                title_mr VARCHAR(200) NOT NULL,
                summary_en VARCHAR(500) NOT NULL,
                summary_mr VARCHAR(500) NOT NULL,
                benefit_en VARCHAR(255) NOT NULL,
                benefit_mr VARCHAR(255) NOT NULL,
                required_docs_en VARCHAR(600) NOT NULL,
                required_docs_mr VARCHAR(600) NOT NULL,
                portal_name VARCHAR(80) NOT NULL,
                official_url VARCHAR(300) NOT NULL,
                keywords VARCHAR(400),
                active BOOLEAN NOT NULL DEFAULT TRUE
            )
            """;

    private static final String CREATE_EMPLOYEES_SQL = """
            CREATE TABLE IF NOT EXISTS employees (
                id BIGINT AUTO_INCREMENT PRIMARY KEY,
                admin_id BIGINT NOT NULL,
                full_name VARCHAR(100) NOT NULL,
                phone VARCHAR(15) NOT NULL,
                role VARCHAR(50) NOT NULL,
                shift VARCHAR(20) NOT NULL,
                joining_date DATE,
                monthly_salary DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
                paid_amount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
                active BOOLEAN NOT NULL DEFAULT TRUE,
                created_at DATETIME(6) NOT NULL,
                updated_at DATETIME(6) NOT NULL,
                CONSTRAINT uk_employees_admin_phone UNIQUE (admin_id, phone),
                CONSTRAINT fk_employees_admin FOREIGN KEY (admin_id) REFERENCES users(id)
            )
            """;

    private final GovernmentSchemeRepository schemeRepository;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        ensureSchemaExists();
        List<GovernmentScheme> schemes = List.of(
                GovernmentScheme.builder()
                        .code("KCC_AH")
                        .category("LOAN")
                        .titleEn("Kisan Credit Card (KCC) - Animal Husbandry")
                        .titleMr("किसान क्रेडिट कार्ड (KCC) - पशुपालन")
                        .summaryEn("Working capital bank loan for cattle feed, fodder, medicines, and daily dairy farm expenses.")
                        .summaryMr("जनावरांचे खाद्य, वैरण, औषधे आणि दैनंदिन दुग्ध व्यवसायाच्या खर्चासाठी स्वस्त दरात बँक कर्ज.")
                        .benefitEn("Collateral-free loan up to Rs. 1.60 Lakh at ~4% effective interest on timely repayment")
                        .benefitMr("₹१.६० लाखांपर्यंत विनातारण कर्ज; वेळेवर परतफेड केल्यास सुमारे ४% व्याजदर")
                        .requiredDocsEn("Aadhaar Card|Bank Passbook|7/12 & 8-A Extract|Dairy Milk Income Proof (DAIRY360)|Passport Photo")
                        .requiredDocsMr("आधार कार्ड|बँक पासबुक|७/१२ व ८-अ उतारा|दूध उत्पन्न प्रमाणपत्र (DAIRY360)|पासपोर्ट फोटो")
                        .portalName("JanSamarth Portal")
                        .officialUrl("https://www.jansamarth.in")
                        .keywords("loan,kcc,credit,milking,machine,cooler,chiller,chaff,kadba,cutter,cow,buffalo,shed,feed")
                        .active(true)
                        .build(),
                GovernmentScheme.builder()
                        .code("MAHADBT_EQUIP")
                        .category("EQUIPMENT")
                        .titleEn("MahaDBT - Dairy Cattle & Equipment Subsidy")
                        .titleMr("महाडीबीटी - दुधाळ जनावरे व दूध यंत्र अनुदान")
                        .summaryEn("State subsidy for buying milking machines, chaff cutters, bulk milk coolers, and high-yield cows/buffaloes.")
                        .summaryMr("मिल्किंग मशीन, कडबा कुट्टी यंत्र, मिल्क कुलर आणि दुधाळ गायी/म्हशी खरेदीसाठी शासकीय अनुदान.")
                        .benefitEn("50% to 75% subsidy depending on farmer category (General / SC-ST / Women)")
                        .benefitMr("प्रवर्गानुसार (सर्वसाधारण / अनुसूचित जाती-जमाती / महिला) ५०% ते ७५% अनुदान")
                        .requiredDocsEn("Aadhaar Card|7/12 & 8-A Extract|Bank Passbook (Aadhaar Seeded)|Caste Certificate (if applicable)|Equipment Quotation")
                        .requiredDocsMr("आधार कार्ड|७/१२ व ८-अ उतारा|बँक पासबुक (आधार लिंक)|जातीचा दाखला (लागू असल्यास)|यंत्राचे कोटेशन")
                        .portalName("MahaDBT Portal")
                        .officialUrl("https://mahadbt.maharashtra.gov.in")
                        .keywords("milking,milk machine,machine,chaff,kadba,kutty,cutter,cooler,chiller,bulk,tank,lactometer,analyzer,cow,buffalo")
                        .active(true)
                        .build(),
                GovernmentScheme.builder()
                        .code("NLM_DAIRY")
                        .category("EQUIPMENT")
                        .titleEn("National Livestock Mission (NLM)")
                        .titleMr("राष्ट्रीय पशुधन अभियान (NLM)")
                        .summaryEn("Central government capital subsidy for dairy entrepreneurship, silage/fodder units, and farm modernization.")
                        .summaryMr("दुग्ध व्यवसाय विस्तार, मुरघास/वैरण प्रकल्प आणि आधुनिक डेअरी यंत्रसामग्रीसाठी केंद्र सरकारचे अनुदान.")
                        .benefitEn("50% capital subsidy on eligible dairy & fodder project cost")
                        .benefitMr("पात्र प्रकल्प खर्चावर थेट ५०% भांडवली अनुदान")
                        .requiredDocsEn("Aadhaar & PAN Card|Bank Account & Cancelled Cheque|Project Report|Land / Shed Proof|Dairy Milk Income Proof (DAIRY360)")
                        .requiredDocsMr("आधार व पॅन कार्ड|बँक खाते व कॅन्सल चेक|प्रकल्प अहवाल|जागा / गोठा पुरावा|दूध उत्पन्न प्रमाणपत्र (DAIRY360)")
                        .portalName("NLM Udyamimitra")
                        .officialUrl("https://nlm.udyamimitra.in")
                        .keywords("milking,milk machine,chiller,cooler,bulk,silage,chaff,kadba,cutter,shed,dairy,processing")
                        .active(true)
                        .build(),
                GovernmentScheme.builder()
                        .code("LIVESTOCK_INSURANCE")
                        .category("INSURANCE")
                        .titleEn("Livestock Insurance Scheme")
                        .titleMr("पशुधन विमा योजना")
                        .summaryEn("Protects farmers against financial loss from accidental death or fatal disease of cows and buffaloes.")
                        .summaryMr("दुभत्या गायी किंवा म्हशींचा आजार किंवा अपघाताने मृत्यू झाल्यास आर्थिक नुकसानीपासून संरक्षण.")
                        .benefitEn("Government subsidizes a major share of the cattle insurance premium")
                        .benefitMr("विमा हप्त्याचा मोठा हिस्सा शासन भरते; शेतकऱ्याला अत्यंत कमी हप्ता")
                        .requiredDocsEn("Aadhaar Card|Cattle Ear-Tag Number|Veterinary Health Certificate|Bank Passbook")
                        .requiredDocsMr("आधार कार्ड|जनावराचा कानातील टॅग नंबर|पशुवैद्यकीय आरोग्य प्रमाणपत्र|बँक पासबुक")
                        .portalName("MahaDBT / Animal Husbandry")
                        .officialUrl("https://mahadbt.maharashtra.gov.in")
                        .keywords("insurance,tag,ear tag,cow,buffalo,cattle")
                        .active(true)
                        .build(),
                GovernmentScheme.builder()
                        .code("CATTLE_SHED_MGNREGA")
                        .category("CATTLE_SHED")
                        .titleEn("Cattle Shed Subsidy (MGNREGA / Gram Samruddhi)")
                        .titleMr("गोठा बांधकाम अनुदान (मनरेगा / ग्राम समृद्धी)")
                        .summaryEn("Financial assistance for building a clean, concrete cattle shed with proper drainage and mangers.")
                        .summaryMr("जनावरांसाठी पक्का गोठा, गव्हाण आणि मलमूत्र निचरा व्यवस्थेसाठी बांधकाम अनुदान.")
                        .benefitEn("Financial support for shed material & labor for eligible small/marginal farmers")
                        .benefitMr("पात्र अल्पभूधारक शेतकऱ्यांना गोठा बांधकामासाठी साहित्य व मजुरी अनुदान")
                        .requiredDocsEn("Aadhaar Card|Job Card (MGNREGA)|7/12 & 8-A Extract|Gram Panchayat Resolution|Bank Passbook")
                        .requiredDocsMr("आधार कार्ड|मनरेगा जॉब कार्ड|७/१२ व ८-अ उतारा|ग्रामपंचायत ठराव|बँक पासबुक")
                        .portalName("Gram Panchayat / Setu")
                        .officialUrl("https://nrega.nic.in")
                        .keywords("shed,gotha,mat,rubber mat,fan,sprinkler,water,trough,manger,building")
                        .active(true)
                        .build(),
                GovernmentScheme.builder()
                        .code("FODDER_CHAFF")
                        .category("FODDER")
                        .titleEn("Fodder Development & Chaff Cutter Scheme")
                        .titleMr("वैरण विकास व कडबा कुट्टी योजना")
                        .summaryEn("Support for high-nutrition green fodder seeds and chaff cutters to reduce feed wastage and boost milk FAT.")
                        .summaryMr("पौष्टिक हिरव्या चाऱ्याचे बियाणे आणि कडबा कुट्टी यंत्रासाठी अनुदान, ज्यामुळे खाद्याची बचत होते.")
                        .benefitEn("Subsidized fodder seeds and chaff-cutting equipment under state schemes")
                        .benefitMr("वैरण बियाणे व कडबा कुट्टी यंत्रावर शासकीय अनुदान")
                        .requiredDocsEn("Aadhaar Card|7/12 Extract|Bank Passbook|Farmer ID / MahaDBT Registration")
                        .requiredDocsMr("आधार कार्ड|७/१२ उतारा|बँक पासबुक|महाडीबीटी नोंदणी")
                        .portalName("MahaDBT Portal")
                        .officialUrl("https://mahadbt.maharashtra.gov.in")
                        .keywords("chaff,kadba,kutty,cutter,fodder,silage,grass,seed,grinder")
                        .active(true)
                        .build(),
                GovernmentScheme.builder()
                        .code("RASHTRIYA_GOKUL")
                        .category("BREED")
                        .titleEn("Rashtriya Gokul Mission (RGM)")
                        .titleMr("राष्ट्रीय गोकुळ मिशन (RGM)")
                        .summaryEn("Breed improvement, subsidized Artificial Insemination (AI), and indigenous dairy cow support.")
                        .summaryMr("देशी गायींचे संवर्धन, सुधारित कृत्रिम रेतन (AI) सेवा आणि दूध उत्पादन वाढीसाठी मदत.")
                        .benefitEn("Subsidized/free quality Artificial Insemination & indigenous breed support")
                        .benefitMr("अल्प दरात / मोफत उच्च प्रतीची कृत्रिम रेतन (AI) सेवा व देशी गोवंश सहाय्य")
                        .requiredDocsEn("Aadhaar Card|Cattle Ear-Tag Number|Local Veterinary Center Registration")
                        .requiredDocsMr("आधार कार्ड|जनावराचा टॅग नंबर|जवळच्या पशुवैद्यकीय दवाखान्यात नोंदणी")
                        .portalName("DAHD / Vet Center")
                        .officialUrl("https://dahd.nic.in")
                        .keywords("breed,semen,ai,gir,sahiwal,indigenous,cow")
                        .active(true)
                        .build()
        );

        for (GovernmentScheme scheme : schemes) {
            schemeRepository.findByCode(scheme.getCode()).ifPresentOrElse(
                    existing -> {
                        if (existing.getKeywords() == null || existing.getKeywords().isBlank()) {
                            existing.setKeywords(scheme.getKeywords());
                            schemeRepository.save(existing);
                        }
                    },
                    () -> schemeRepository.save(scheme)
            );
        }
    }

    private void ensureSchemaExists() {
        jdbcTemplate.execute(CREATE_GOVERNMENT_SCHEMES_SQL);
        jdbcTemplate.execute(CREATE_EMPLOYEES_SQL);

        // Ensure UTF-8 (utf8mb4) on MySQL so Marathi scheme fields insert cleanly; ignored on H2.
        try {
            jdbcTemplate.execute(
                    "ALTER TABLE government_schemes CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        } catch (Exception ex) {
            log.debug("Skipping utf8mb4 conversion for government_schemes: {}", ex.getMessage());
        }

        // Add vendors.vendor_type if missing on production DB; ignored if column already exists.
        try {
            jdbcTemplate.execute(
                    "ALTER TABLE vendors ADD COLUMN vendor_type VARCHAR(20) NOT NULL DEFAULT 'EQUIPMENT'");
        } catch (Exception ex) {
            log.debug("Skipping vendors.vendor_type column migration: {}", ex.getMessage());
        }
    }
}
