package com.example.domain

import com.example.model.ClinicalDepartmentOption
import com.example.model.CustomDepartment
import com.example.model.Department

object ClinicalDepartments {

    val standardDepartments: List<ClinicalDepartmentOption> = listOf(
        ClinicalDepartmentOption("std_medical", "Medical", "MED"),
        ClinicalDepartmentOption("std_surgical", "Surgical", "SURG"),
        ClinicalDepartmentOption("std_emergency", "Emergency", "ED"),
        ClinicalDepartmentOption("std_icu", "ICU", "ICU"),
        ClinicalDepartmentOption("std_hdu", "HDU", "HDU"),
        ClinicalDepartmentOption("std_paediatric", "Paediatric", "PAED"),
        ClinicalDepartmentOption("std_neonatal", "Neonatal", "NICU"),
        ClinicalDepartmentOption("std_maternity", "Maternity", "MAT"),
        ClinicalDepartmentOption("std_obgyn", "Obstetrics and Gynaecology", "OBGYN"),
        ClinicalDepartmentOption("std_ot", "Operating Theatre", "OT"),
        ClinicalDepartmentOption("std_recovery", "Recovery", "REC"),
        ClinicalDepartmentOption("std_cardiology", "Cardiology", "CARD"),
        ClinicalDepartmentOption("std_oncology", "Oncology", "ONC"),
        ClinicalDepartmentOption("std_orthopaedics", "Orthopaedics", "ORTHO"),
        ClinicalDepartmentOption("std_psychiatry", "Psychiatry", "PSYCH"),
        ClinicalDepartmentOption("std_opd", "Outpatient Department", "OPD"),
        ClinicalDepartmentOption("std_laboratory", "Laboratory", "LAB"),
        ClinicalDepartmentOption("std_dialysis", "Dialysis", "DIAL"),
        ClinicalDepartmentOption("std_other", "Other", "OTH")
    )

    fun mergeDepartments(
        orgDepartments: List<Department>,
        customDepartments: List<CustomDepartment>
    ): List<ClinicalDepartmentOption> {
        val merged = LinkedHashMap<String, ClinicalDepartmentOption>()

        orgDepartments.filter { it.active && it.name.isNotBlank() }.forEach { dept ->
            val key = dept.name.trim().lowercase()
            merged[key] = ClinicalDepartmentOption(
                id = dept.id,
                name = dept.name.trim(),
                code = dept.code.ifBlank { dept.name.take(4).uppercase() },
                isOfficialCatalog = true,
                isCustomUserDept = false
            )
        }

        standardDepartments.forEach { std ->
            val key = std.name.trim().lowercase()
            if (!merged.containsKey(key)) {
                merged[key] = std
            }
        }

        customDepartments.filter { it.active && it.name.isNotBlank() }.forEach { custom ->
            val key = custom.name.trim().lowercase()
            if (!merged.containsKey(key)) {
                merged[key] = ClinicalDepartmentOption(
                    id = custom.id,
                    name = custom.name.trim(),
                    code = custom.code.ifBlank { custom.name.take(4).uppercase() },
                    isOfficialCatalog = false,
                    isCustomUserDept = true
                )
            }
        }

        return merged.values.toList()
    }
}
