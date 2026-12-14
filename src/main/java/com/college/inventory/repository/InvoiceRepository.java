package com.college.inventory.repository;

import com.college.inventory.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    List<Invoice> findByRequestIdOrderByUploadedAtDesc(Long requestId);
}
