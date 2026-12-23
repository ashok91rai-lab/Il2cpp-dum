use serde::Serialize;

use crate::elf::ElfSummary;
use crate::metadata::MetadataSummary;

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
pub enum ValidationLevel {
    Ok,
    Warning,
    Error,
}

#[derive(Debug, Clone, Serialize)]
pub struct ValidationFinding {
    pub level: ValidationLevel,
    pub title: String,
    pub detail: String,
}

#[derive(Debug, Clone, Serialize)]
pub struct ValidationReport {
    pub tool: String,
    pub elf_validated: bool,
    pub metadata_validated: bool,
    pub elf_architecture: Option<String>,
    pub metadata_version: Option<i32>,
    pub metadata_version_supported: Option<bool>,
    pub findings: Vec<ValidationFinding>,
}

pub fn build_validation_report(
    elf: Option<&ElfSummary>,
    metadata: Option<&MetadataSummary>,
) -> ValidationReport {
    let mut findings = Vec::new();

    if let Some(e) = elf {
        findings.push(ValidationFinding {
            level: ValidationLevel::Ok,
            title: format!("ELF{} {} validated", e.elf_class, e.machine_name),
            detail: format!(
                "{} segment(s), {} section(s), {} symbol(s), stripped={}.",
                e.segments.len(),
                e.sections.len(),
                e.symbols.len(),
                e.is_stripped
            ),
        });
        for w in &e.warnings {
            findings.push(ValidationFinding {
                level: ValidationLevel::Warning,
                title: "ELF warning".to_string(),
                detail: w.clone(),
            });
        }
    }

    if let Some(m) = metadata {
        let level = if m.fully_supported_version {
            ValidationLevel::Ok
        } else {
            ValidationLevel::Warning
        };
        findings.push(ValidationFinding {
            level,
            title: format!("IL2CPP metadata v{} detected", m.version),
            detail: format!(
                "{} image(s), {} type(s), {} method(s), {} field(s).",
                m.image_names.len(),
                m.type_count,
                m.method_count,
                m.field_count
            ),
        });
        for w in &m.warnings {
            findings.push(ValidationFinding {
                level: ValidationLevel::Warning,
                title: "Metadata warning".to_string(),
                detail: w.clone(),
            });
        }
    }

    if elf.is_none() && metadata.is_none() {
        findings.push(ValidationFinding {
            level: ValidationLevel::Error,
            title: "No inputs validated".to_string(),
            detail: "Provide libil2cpp.so and/or global-metadata.dat.".to_string(),
        });
    }

    ValidationReport {
        tool: "IL2CPP Toolkit".to_string(),
        elf_validated: elf.is_some(),
        metadata_validated: metadata.is_some(),
        elf_architecture: elf.map(|e| e.machine_name.clone()),
        metadata_version: metadata.map(|m| m.version),
        metadata_version_supported: metadata.map(|m| m.fully_supported_version),
        findings,
    }
}
