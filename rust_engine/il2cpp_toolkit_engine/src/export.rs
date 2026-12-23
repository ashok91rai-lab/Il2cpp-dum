use serde::Serialize;

use crate::elf::ElfSummary;
use crate::metadata::MetadataSummary;
use crate::validation::ValidationReport;

#[derive(Debug, Clone, Serialize)]
pub struct ProcessingReport {
    pub tool: String,
    pub engine: String,
    pub elf_file_name: Option<String>,
    pub metadata_file_name: Option<String>,
    pub metadata_version: Option<i32>,
    pub type_count: usize,
    pub method_count: usize,
    pub field_count: usize,
    pub string_literal_count: usize,
    pub validation: ValidationReport,
}

pub fn build_processing_report_json(
    elf: Option<&ElfSummary>,
    metadata: Option<&MetadataSummary>,
    validation: ValidationReport,
) -> Result<String, serde_json::Error> {
    let report = ProcessingReport {
        tool: "IL2CPP Toolkit".to_string(),
        engine: format!("il2cpp_toolkit_engine/{}", env!("CARGO_PKG_VERSION")),
        elf_file_name: elf.map(|e| e.file_name.clone()),
        metadata_file_name: metadata.map(|m| m.file_name.clone()),
        metadata_version: metadata.map(|m| m.version),
        type_count: metadata.map(|m| m.type_count).unwrap_or(0),
        method_count: metadata.map(|m| m.method_count).unwrap_or(0),
        field_count: metadata.map(|m| m.field_count).unwrap_or(0),
        string_literal_count: metadata.map(|m| m.string_literal_count).unwrap_or(0),
        validation,
    };
    serde_json::to_string_pretty(&report)
}
