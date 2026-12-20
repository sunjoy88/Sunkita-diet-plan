package com.example.data

data class LabTestSpec(
    val id: String,
    val name: String,
    val shortName: String,
    val panel: String,
    val primaryUnit: String,
    val altUnit: String = "",
    val defaultRefRange: String,
    val note: String = "",
)

/**
 * Comprehensive adult clinical laboratory master catalog covering major outpatient panels.
 * Reference ranges reflect standard Indian/international adult lab intervals; clinicians
 * can override any interval to match the patient's printed laboratory report.
 */
object LabTestCatalog {
    val panels: List<String> = listOf(
        "Glycemic",
        "Renal",
        "Electrolytes",
        "Lipid",
        "Liver",
        "CBC",
        "Thyroid",
        "Vitamins & Minerals",
        "Inflammatory",
    )

    val all: List<LabTestSpec> = listOf(
        // Glycemic
        LabTestSpec("fbs", "Fasting Blood Glucose", "FBS", "Glycemic", "mg/dL", "mmol/L", "70–100", "Prediabetes: 100–125"),
        LabTestSpec("ppbs", "Post-Prandial Glucose (2h)", "PPBS", "Glycemic", "mg/dL", "mmol/L", "<140", "Prediabetes: 140–199"),
        LabTestSpec("rbs", "Random Blood Glucose", "RBS", "Glycemic", "mg/dL", "mmol/L", "<140"),
        LabTestSpec("hba1c", "HbA1c (Glycated Hb)", "HbA1c", "Glycemic", "%", "mmol/mol", "<5.7", "Diabetes: >=6.5%"),
        LabTestSpec("fasting_insulin", "Fasting Insulin", "Insulin", "Glycemic", "µIU/mL", "pmol/L", "2.6–24.9"),
        LabTestSpec("homa_ir", "HOMA-IR", "HOMA-IR", "Glycemic", "ratio", "", "<2.0"),
        LabTestSpec("c_peptide", "Fasting C-Peptide", "C-Peptide", "Glycemic", "ng/mL", "nmol/L", "0.8–3.8"),

        // Renal (KFT / RFT)
        LabTestSpec("creatinine", "Serum Creatinine", "Creatinine", "Renal", "mg/dL", "µmol/L", "0.6–1.3", "M: 0.7–1.3 · F: 0.6–1.1"),
        LabTestSpec("egfr", "eGFR", "eGFR", "Renal", "mL/min/1.73m²", "", ">60", "Stage 3+ CKD: <60"),
        LabTestSpec("urea", "Serum Urea", "Urea", "Renal", "mg/dL", "mmol/L", "15–45"),
        LabTestSpec("bun", "Blood Urea Nitrogen", "BUN", "Renal", "mg/dL", "mmol/L", "7–20"),
        LabTestSpec("uric_acid", "Serum Uric Acid", "Uric Acid", "Renal", "mg/dL", "µmol/L", "3.5–7.2", "M: 3.5–7.2 · F: 2.6–6.0"),
        LabTestSpec("uacr", "Urine Albumin-Creatinine Ratio", "uACR", "Renal", "mg/g", "", "<30"),
        LabTestSpec("cystatin_c", "Cystatin C", "Cystatin C", "Renal", "mg/L", "", "0.5–1.0"),

        // Electrolytes
        LabTestSpec("sodium", "Sodium (Na+)", "Na+", "Electrolytes", "mmol/L", "mEq/L", "135–145"),
        LabTestSpec("potassium", "Potassium (K+)", "K+", "Electrolytes", "mmol/L", "mg/dL", "3.5–5.1"),
        LabTestSpec("chloride", "Chloride (Cl-)", "Cl-", "Electrolytes", "mmol/L", "mEq/L", "96–106"),
        LabTestSpec("bicarbonate", "Bicarbonate (HCO3-)", "HCO3-", "Electrolytes", "mmol/L", "mEq/L", "22–29"),
        LabTestSpec("calcium_total", "Calcium (Total)", "Ca", "Electrolytes", "mg/dL", "mmol/L", "8.5–10.2"),
        LabTestSpec("calcium_ionized", "Calcium (Ionized)", "iCa", "Electrolytes", "mmol/L", "mg/dL", "1.12–1.32"),
        LabTestSpec("phosphorus", "Serum Phosphorus", "PO4", "Electrolytes", "mg/dL", "mmol/L", "2.5–4.5"),
        LabTestSpec("magnesium", "Serum Magnesium", "Mg", "Electrolytes", "mg/dL", "mmol/L", "1.7–2.2"),

        // Lipid Profile
        LabTestSpec("chol_total", "Total Cholesterol", "TC", "Lipid", "mg/dL", "mmol/L", "<200"),
        LabTestSpec("triglycerides", "Triglycerides", "TG", "Lipid", "mg/dL", "mmol/L", "<150"),
        LabTestSpec("hdl", "HDL Cholesterol", "HDL", "Lipid", "mg/dL", "mmol/L", ">40", "M: >40 · F: >50"),
        LabTestSpec("ldl", "LDL Cholesterol", "LDL", "Lipid", "mg/dL", "mmol/L", "<100"),
        LabTestSpec("vldl", "VLDL Cholesterol", "VLDL", "Lipid", "mg/dL", "mmol/L", "2–30"),
        LabTestSpec("non_hdl", "Non-HDL Cholesterol", "Non-HDL", "Lipid", "mg/dL", "mmol/L", "<130"),
        LabTestSpec("apob", "Apolipoprotein B", "ApoB", "Lipid", "mg/dL", "g/L", "<90"),
        LabTestSpec("lp_a", "Lipoprotein (a)", "Lp(a)", "Lipid", "mg/dL", "nmol/L", "<30"),

        // Liver (LFT)
        LabTestSpec("bili_total", "Total Bilirubin", "T. Bil", "Liver", "mg/dL", "µmol/L", "0.2–1.2"),
        LabTestSpec("bili_direct", "Direct Bilirubin", "D. Bil", "Liver", "mg/dL", "µmol/L", "0.0–0.3"),
        LabTestSpec("bili_indirect", "Indirect Bilirubin", "I. Bil", "Liver", "mg/dL", "µmol/L", "0.2–0.9"),
        LabTestSpec("ast", "SGOT / AST", "AST", "Liver", "U/L", "", "10–40"),
        LabTestSpec("alt", "SGPT / ALT", "ALT", "Liver", "U/L", "", "10–40"),
        LabTestSpec("alp", "Alkaline Phosphatase", "ALP", "Liver", "U/L", "", "44–147"),
        LabTestSpec("ggt", "Gamma-GT", "GGT", "Liver", "U/L", "", "5–61", "M: 10–61 · F: 5–36"),
        LabTestSpec("total_protein", "Total Protein", "Protein", "Liver", "g/dL", "g/L", "6.0–8.3"),
        LabTestSpec("albumin", "Serum Albumin", "Albumin", "Liver", "g/dL", "g/L", "3.5–5.5"),
        LabTestSpec("globulin", "Serum Globulin", "Globulin", "Liver", "g/dL", "g/L", "2.0–3.5"),
        LabTestSpec("ag_ratio", "A/G Ratio", "A/G", "Liver", "ratio", "", "1.0–2.0"),

        // Complete Blood Count (CBC)
        LabTestSpec("hb", "Hemoglobin", "Hb", "CBC", "g/dL", "g/L", "12.0–17.5", "M: 13.5–17.5 · F: 12.0–16.0"),
        LabTestSpec("rbc", "RBC Count", "RBC", "CBC", "million/µL", "", "4.0–5.5", "M: 4.5–5.5 · F: 4.0–5.0"),
        LabTestSpec("pcv", "Hematocrit (PCV)", "PCV", "CBC", "%", "", "36–54", "M: 40–54 · F: 36–48"),
        LabTestSpec("mcv", "MCV", "MCV", "CBC", "fL", "", "80–100"),
        LabTestSpec("mch", "MCH", "MCH", "CBC", "pg", "", "27–33"),
        LabTestSpec("mchc", "MCHC", "MCHC", "CBC", "g/dL", "g/L", "32–36"),
        LabTestSpec("wbc", "WBC Count (TLC)", "WBC", "CBC", "/µL", "", "4000–11000"),
        LabTestSpec("platelets", "Platelet Count", "PLT", "CBC", "/µL", "", "150000–400000"),
        LabTestSpec("esr", "ESR", "ESR", "CBC", "mm/hr", "", "0–20", "M: 0–15 · F: 0–20"),

        // Thyroid (TFT)
        LabTestSpec("tsh", "TSH", "TSH", "Thyroid", "mIU/L", "µIU/mL", "0.4–4.5"),
        LabTestSpec("ft3", "Free T3", "FT3", "Thyroid", "pg/mL", "pmol/L", "2.3–4.2"),
        LabTestSpec("ft4", "Free T4", "FT4", "Thyroid", "ng/dL", "pmol/L", "0.8–1.8"),
        LabTestSpec("total_t3", "Total T3", "T3", "Thyroid", "ng/dL", "nmol/L", "80–200"),
        LabTestSpec("total_t4", "Total T4", "T4", "Thyroid", "µg/dL", "nmol/L", "4.5–12.0"),
        LabTestSpec("anti_tpo", "Anti-TPO Antibodies", "Anti-TPO", "Thyroid", "IU/mL", "", "<35"),

        // Vitamins & Minerals
        LabTestSpec("vit_d", "Vitamin D (25-OH)", "Vit D", "Vitamins & Minerals", "ng/mL", "nmol/L", "30–100", "Deficient <20 · Insuff 20–29"),
        LabTestSpec("vit_b12", "Vitamin B12", "B12", "Vitamins & Minerals", "pg/mL", "pmol/L", "200–900"),
        LabTestSpec("folate", "Serum Folate", "Folate", "Vitamins & Minerals", "ng/mL", "nmol/L", "3.0–17.0"),
        LabTestSpec("iron", "Serum Iron", "Iron", "Vitamins & Minerals", "µg/dL", "µmol/L", "50–180", "M: 65–180 · F: 50–170"),
        LabTestSpec("ferritin", "Serum Ferritin", "Ferritin", "Vitamins & Minerals", "ng/mL", "µg/L", "15–300", "M: 30–300 · F: 15–150"),
        LabTestSpec("tibc", "TIBC", "TIBC", "Vitamins & Minerals", "µg/dL", "", "250–450"),
        LabTestSpec("zinc", "Serum Zinc", "Zinc", "Vitamins & Minerals", "µg/dL", "µmol/L", "60–120"),

        // Inflammatory & Metabolic
        LabTestSpec("crp", "C-Reactive Protein (CRP)", "CRP", "Inflammatory", "mg/L", "", "<5.0"),
        LabTestSpec("hs_crp", "High-Sensitivity CRP", "hs-CRP", "Inflammatory", "mg/L", "", "<1.0", "Moderate risk: 1.0–3.0"),
        LabTestSpec("homocysteine", "Homocysteine", "Hcy", "Inflammatory", "µmol/L", "", "5–15"),
        LabTestSpec("pth", "Intact PTH", "PTH", "Inflammatory", "pg/mL", "pmol/L", "15–65"),
    )

    fun search(query: String): List<LabTestSpec> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return all
        return all.filter {
            it.name.lowercase().contains(q) ||
                it.shortName.lowercase().contains(q) ||
                it.panel.lowercase().contains(q)
        }
    }

    fun findByName(name: String): LabTestSpec? {
        val clean = name.trim().lowercase()
        return all.firstOrNull {
            it.name.lowercase() == clean || it.shortName.lowercase() == clean
        }
    }
}
