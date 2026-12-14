package com.college.inventory.service;

import com.college.inventory.dto.MonthlyStockSummary;
import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.Role;
import com.college.inventory.exception.ResourceNotFoundException;
import com.college.inventory.exception.UnauthorizedOperationException;
import com.college.inventory.repository.*;
import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final Font TITLE_FONT = new Font(Font.HELVETICA, 14, Font.BOLD);
    private static final Font SUB_FONT = new Font(Font.HELVETICA, 10, Font.NORMAL, Color.DARK_GRAY);
    private static final Font HEADER_FONT = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);
    private static final Font CELL_FONT = new Font(Font.HELVETICA, 9, Font.NORMAL);

    private final RequestRepository requestRepository;
    private final RequestService requestService;
    private final ItemRepository itemRepository;
    private final StockService stockService;
    private final ExcelImportLogRepository excelImportLogRepository;
    private final PdfExportLogRepository pdfExportLogRepository;
    private final AuditService auditService;

    @Transactional
    public byte[] generateRequestIndentPdf(Long requestId, User currentUser, String ipAddress) {
        Request request = requestRepository.findById(requestId)
            .orElseThrow(() -> new ResourceNotFoundException("Request not found: " + requestId));

        if (currentUser.getRole() == Role.DEPARTMENT
            && !request.getDepartment().getId().equals(currentUser.getDepartment().getId())) {
            throw new UnauthorizedOperationException("Cannot export another department's request");
        }

        String fileName = "indent_" + request.getRequestNo() + ".pdf";
        byte[] pdf = buildPdf(doc -> {
            doc.add(new Paragraph("COLLEGE STOCK & INVENTORY - INDENT REPORT", TITLE_FONT));
            doc.add(new Paragraph("Request No: " + request.getRequestNo()
                + " | Department: " + request.getDepartment().getName()
                + " | Status: " + requestService.getVisibleStatus(request, currentUser.getRole()), SUB_FONT));
            doc.add(new Paragraph("Created: " + DT_FMT.format(request.getCreatedAt())
                + " | Remarks: " + (request.getRemarks() != null ? request.getRemarks() : "-"), SUB_FONT));
            doc.add(Chunk.NEWLINE);

            PdfPTable table = createTable(new float[]{2f, 4f, 1.5f, 1.5f, 1.5f, 1.5f});
            addHeaders(table, "Code", "Item Name", "Requested", "IETW Rec.", "GSSSR Appr.", "Issued");
            for (RequestItem line : request.getItems()) {
                addCell(table, line.getItem().getCode());
                addCell(table, line.getItem().getName());
                addCell(table, String.valueOf(line.getRequestedQty()));
                addCell(table, line.getIetwRecommendedQty() != null ? String.valueOf(line.getIetwRecommendedQty()) : "-");
                addCell(table, line.getGsssrApprovedQty() != null ? String.valueOf(line.getGsssrApprovedQty()) : "-");
                addCell(table, String.valueOf(line.getIssuedQty()));
            }
            doc.add(table);
        });

        logPdfExport(currentUser, fileName, request.getItems().size(), ipAddress);
        return pdf;
    }

    @Transactional
    @PreAuthorize("hasAnyRole('IETW', 'GSSSR')")
    public byte[] generateStockBookPdf(Long itemId, LocalDateTime from, LocalDateTime to, User currentUser, String ipAddress) {
        Item item = itemRepository.findById(itemId)
            .orElseThrow(() -> new ResourceNotFoundException("Item not found: " + itemId));
        List<StockBook> entries = stockService.getStockBook(itemId, from, to);

        String fileName = "stock_book_" + item.getCode() + ".pdf";
        byte[] pdf = buildPdf(doc -> {
            doc.add(new Paragraph("STOCK BOOK LEDGER - " + item.getCode() + " (" + item.getName() + ")", TITLE_FONT));
            doc.add(new Paragraph("Current Balance: " + item.getQuantity() + " " + item.getUnit(), SUB_FONT));
            doc.add(Chunk.NEWLINE);

            PdfPTable table = createTable(new float[]{2.5f, 2f, 1.5f, 1.5f, 1.5f, 3.5f});
            addHeaders(table, "Date", "Type", "Inward", "Outward", "Balance", "Remarks");
            for (StockBook entry : entries) {
                addCell(table, DT_FMT.format(entry.getEntryDate()));
                addCell(table, entry.getTransaction().getType().name());
                addCell(table, String.valueOf(entry.getInwardQty()));
                addCell(table, String.valueOf(entry.getOutwardQty()));
                addCell(table, String.valueOf(entry.getBalance()));
                addCell(table, entry.getTransaction().getRemarks() != null ? entry.getTransaction().getRemarks() : "-");
            }
            doc.add(table);
        });

        logPdfExport(currentUser, fileName, entries.size(), ipAddress);
        return pdf;
    }

    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public byte[] generateMonthlyReportPdf(LocalDateTime from, LocalDateTime to, String label, User currentUser, String ipAddress) {
        List<MonthlyStockSummary> summaries = stockService.getRangeReport(from, to);
        String fileName = "monthly_stock_report.pdf";

        byte[] pdf = buildPdf(doc -> {
            doc.add(new Paragraph("STOCK MOVEMENT REPORT (" + label + ")", TITLE_FONT));
            doc.add(new Paragraph("Period: " + DT_FMT.format(from) + " to " + DT_FMT.format(to), SUB_FONT));
            doc.add(Chunk.NEWLINE);

            PdfPTable table = createTable(new float[]{2f, 4f, 1.5f, 1.5f, 1.8f});
            addHeaders(table, "Item Code", "Item Name", "Total Inward", "Total Outward", "Closing Balance");
            for (MonthlyStockSummary s : summaries) {
                addCell(table, s.getItemCode());
                addCell(table, s.getItemName());
                addCell(table, String.valueOf(s.getTotalInward()));
                addCell(table, String.valueOf(s.getTotalOutward()));
                addCell(table, String.valueOf(s.getClosingBalance()));
            }
            doc.add(table);
        });

        logPdfExport(currentUser, fileName, summaries.size(), ipAddress);
        return pdf;
    }

    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public byte[] generateImportExportLogPdf(User currentUser, String ipAddress) {
        List<ExcelImportLog> imports = excelImportLogRepository.findAllByOrderByCreatedAtDesc();
        List<PdfExportLog> exports = pdfExportLogRepository.findAllByOrderByCreatedAtDesc();

        String fileName = "import_export_logs.pdf";
        byte[] pdf = buildPdf(doc -> {
            doc.add(new Paragraph("EXCEL IMPORT & PDF EXPORT LOGS", TITLE_FONT));
            doc.add(Chunk.NEWLINE);

            doc.add(new Paragraph("Excel/CSV Imports", new Font(Font.HELVETICA, 11, Font.BOLD)));
            PdfPTable impTable = createTable(new float[]{2.5f, 4f, 1.5f, 2.5f});
            addHeaders(impTable, "User", "File Name", "Rows", "Timestamp");
            for (ExcelImportLog log : imports) {
                addCell(impTable, log.getUser().getUsername());
                addCell(impTable, log.getFileName());
                addCell(impTable, String.valueOf(log.getRowCount()));
                addCell(impTable, DT_FMT.format(log.getCreatedAt()));
            }
            doc.add(impTable);
            doc.add(Chunk.NEWLINE);

            doc.add(new Paragraph("PDF Exports", new Font(Font.HELVETICA, 11, Font.BOLD)));
            PdfPTable expTable = createTable(new float[]{2.5f, 4f, 1.5f, 2.5f});
            addHeaders(expTable, "User", "File Name", "Rows", "Timestamp");
            for (PdfExportLog log : exports) {
                addCell(expTable, log.getUser().getUsername());
                addCell(expTable, log.getFileName());
                addCell(expTable, String.valueOf(log.getRowCount()));
                addCell(expTable, DT_FMT.format(log.getCreatedAt()));
            }
            doc.add(expTable);
        });

        logPdfExport(currentUser, fileName, imports.size() + exports.size(), ipAddress);
        return pdf;
    }

    private void logPdfExport(User user, String fileName, int rowCount, String ipAddress) {
        pdfExportLogRepository.save(PdfExportLog.builder()
            .user(user)
            .fileName(fileName)
            .rowCount(rowCount)
            .build());
        auditService.logActivity(user, "PDF_EXPORT", "Exported " + fileName + " (" + rowCount + " rows)", ipAddress);
    }

    @FunctionalInterface
    private interface PdfContentWriter {
        void write(Document doc) throws DocumentException;
    }

    private byte[] buildPdf(PdfContentWriter writer) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();
            writer.write(doc);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate PDF report", e);
        }
    }

    private PdfPTable createTable(float[] widths) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingBefore(6);
        return table;
    }

    private void addHeaders(PdfPTable table, String... headers) {
        for (String h : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(h, HEADER_FONT));
            cell.setBackgroundColor(new Color(33, 37, 41));
            cell.setPadding(6);
            table.addCell(cell);
        }
    }

    private void addCell(PdfPTable table, String text) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", CELL_FONT));
        cell.setPadding(5);
        table.addCell(cell);
    }
}
