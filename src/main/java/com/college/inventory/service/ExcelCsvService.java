package com.college.inventory.service;

import com.college.inventory.entity.*;
import com.college.inventory.entity.enums.TransactionType;
import com.college.inventory.exception.BusinessException;
import com.college.inventory.repository.*;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ExcelCsvService {

    private final ItemRepository itemRepository;
    private final CategoryRepository categoryRepository;
    private final RequestRepository requestRepository;
    private final ExcelImportLogRepository excelImportLogRepository;
    private final StockService stockService;
    private final AuditService auditService;

    /**
     * Imports items from .xlsx or .csv with columns in exact order:
     * code, name, category, quantity, unit, price, min, location, description.
     * Creates INWARD StockTransaction + StockBook entry ONLY for newly created items with quantity > 0.
     */
    @Transactional
    @PreAuthorize("hasRole('GSSSR')")
    public int importItems(MultipartFile file, User currentUser, String ipAddress) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Please upload a non-empty .xlsx or .csv file");
        }
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        String lower = fileName.toLowerCase(Locale.ROOT);

        List<String[]> rows;
        try {
            if (lower.endsWith(".csv")) {
                rows = parseCsv(file.getInputStream());
            } else if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
                rows = parseExcel(file.getInputStream());
            } else {
                throw new BusinessException("Unsupported file format. Upload .xlsx or .csv");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("Failed to parse import file: " + e.getMessage());
        }

        if (rows.size() <= 1) {
            throw new BusinessException("Import file must contain a header row and at least one data row");
        }

        int importedCount = 0;
        for (int i = 1; i < rows.size(); i++) {
            String[] cols = rows.get(i);
            if (cols.length < 6 || cols[0].isBlank()) {
                continue;
            }
            String code = cols[0].trim();
            String name = cols[1].trim();
            String categoryName = cols[2].trim();
            int quantity = parseWholeInt(cols[3], "quantity", i + 1);
            String unit = cols[4].trim().isEmpty() ? "Piece" : cols[4].trim();
            BigDecimal price = parsePrice(cols[5], i + 1);
            int minStock = cols.length > 6 && !cols[6].isBlank() ? parseWholeInt(cols[6], "min", i + 1) : 0;
            String location = cols.length > 7 ? cols[7].trim() : "";
            String description = cols.length > 8 ? cols[8].trim() : "";

            Category category = categoryRepository.findByNameIgnoreCase(categoryName)
                .orElseGet(() -> createCategory(categoryName));

            Item existing = itemRepository.findByCode(code).orElse(null);
            if (existing == null) {
                Item newItem = Item.builder()
                    .code(code)
                    .name(name)
                    .category(category)
                    .quantity(0)
                    .unit(unit)
                    .price(price)
                    .minStock(minStock)
                    .location(location)
                    .description(description)
                    .active(true)
                    .build();
                Item saved = itemRepository.save(newItem);

                if (quantity > 0) {
                    stockService.recordTransaction(
                        saved.getId(),
                        TransactionType.INWARD,
                        quantity,
                        "Initial stock imported from " + fileName,
                        currentUser
                    );
                }
            } else {
                existing.setName(name);
                existing.setCategory(category);
                existing.setUnit(unit);
                existing.setPrice(price);
                existing.setMinStock(minStock);
                existing.setLocation(location);
                existing.setDescription(description);
                itemRepository.save(existing);
            }
            importedCount++;
        }

        excelImportLogRepository.save(ExcelImportLog.builder()
            .user(currentUser)
            .fileName(fileName)
            .rowCount(importedCount)
            .build());
        auditService.logActivity(currentUser, "EXCEL_IMPORT", "Imported " + importedCount + " item(s) from " + fileName, ipAddress);

        return importedCount;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('GSSSR')")
    public byte[] exportStock(String format) {
        List<Item> items = itemRepository.findAll();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Code", "Name", "Category", "Quantity", "Unit", "Price", "Min Stock", "Location", "Active"});
        for (Item item : items) {
            rows.add(new String[]{
                item.getCode(),
                item.getName(),
                item.getCategory().getName(),
                String.valueOf(item.getQuantity()),
                item.getUnit(),
                item.getPrice().toPlainString(),
                String.valueOf(item.getMinStock()),
                item.getLocation() != null ? item.getLocation() : "",
                String.valueOf(item.isActive())
            });
        }
        return writeTabular(rows, "Stock", format);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('GSSSR')")
    public byte[] exportCategories(String format) {
        List<Category> categories = categoryRepository.findAll();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"ID", "Code", "Name"});
        for (Category cat : categories) {
            rows.add(new String[]{String.valueOf(cat.getId()), cat.getCode(), cat.getName()});
        }
        return writeTabular(rows, "Categories", format);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('GSSSR')")
    public byte[] exportRequests(String format) {
        List<Request> requests = requestRepository.findAll();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Request No", "Department", "Status", "Created By", "Created At", "Source IDs"});
        for (Request req : requests) {
            rows.add(new String[]{
                req.getRequestNo(),
                req.getDepartment().getCode(),
                req.getStatus().name(),
                req.getCreatedBy().getUsername(),
                req.getCreatedAt().toString(),
                req.getSourceRequestIds() != null ? req.getSourceRequestIds() : ""
            });
        }
        return writeTabular(rows, "Requests", format);
    }

    private Category createCategory(String name) {
        String baseCode = name.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        if (baseCode.length() > 10) {
            baseCode = baseCode.substring(0, 10);
        }
        if (baseCode.isEmpty()) {
            baseCode = "CAT";
        }
        String code = baseCode;
        int suffix = 1;
        while (categoryRepository.findByCode(code).isPresent()) {
            code = baseCode + suffix++;
        }
        return categoryRepository.save(Category.builder().name(name).code(code).build());
    }

    private byte[] writeTabular(List<String[]> rows, String sheetName, String format) {
        if ("csv".equalsIgnoreCase(format)) {
            StringBuilder sb = new StringBuilder();
            for (String[] row : rows) {
                for (int i = 0; i < row.length; i++) {
                    if (i > 0) sb.append(',');
                    sb.append(escapeCsv(row[i]));
                }
                sb.append('\n');
            }
            return sb.toString().getBytes(StandardCharsets.UTF_8);
        }

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet(sheetName);
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r);
                String[] cols = rows.get(r);
                for (int c = 0; c < cols.length; c++) {
                    row.createCell(c).setCellValue(cols[c]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write Excel export", e);
        }
    }

    private String escapeCsv(String val) {
        if (val == null) return "";
        if (val.contains(",") || val.contains("\"") || val.contains("\n")) {
            return "\"" + val.replace("\"", "\"\"") + "\"";
        }
        return val;
    }

    private List<String[]> parseExcel(InputStream in) throws IOException {
        List<String[]> result = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            for (Row row : sheet) {
                int lastCol = Math.max(row.getLastCellNum(), (short) 9);
                String[] cols = new String[lastCol];
                for (int c = 0; c < lastCol; c++) {
                    Cell cell = row.getCell(c);
                    cols[c] = cell != null ? formatter.formatCellValue(cell).trim() : "";
                }
                result.add(cols);
            }
        }
        return result;
    }

    private List<String[]> parseCsv(InputStream in) throws IOException {
        List<String[]> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    result.add(splitCsvLine(line));
                }
            }
        }
        return result;
    }

    private String[] splitCsvLine(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (ch == ',' && !inQuotes) {
                tokens.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        tokens.add(current.toString().trim());
        return tokens.toArray(new String[0]);
    }

    private int parseWholeInt(String raw, String field, int rowNum) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException("Invalid whole number for '" + field + "' at row " + rowNum + ": " + raw);
        }
    }

    private BigDecimal parsePrice(String raw, int rowNum) {
        try {
            return new BigDecimal(raw.trim()).setScale(2, RoundingMode.HALF_UP);
        } catch (Exception e) {
            throw new BusinessException("Invalid price at row " + rowNum + ": " + raw);
        }
    }
}
