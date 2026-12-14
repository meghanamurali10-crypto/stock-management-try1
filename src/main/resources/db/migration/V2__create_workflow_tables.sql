CREATE TABLE requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_no VARCHAR(40) NOT NULL,
    department_id BIGINT NOT NULL,
    status VARCHAR(40) NOT NULL,
    remarks VARCHAR(1000),
    source_request_ids VARCHAR(1000),
    created_by BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    consolidated_by BIGINT NULL,
    approved_by BIGINT NULL,
    CONSTRAINT uk_requests_request_no UNIQUE (request_no),
    CONSTRAINT fk_requests_department FOREIGN KEY (department_id) REFERENCES departments(id),
    CONSTRAINT fk_requests_created_by FOREIGN KEY (created_by) REFERENCES users(id),
    CONSTRAINT fk_requests_consolidated_by FOREIGN KEY (consolidated_by) REFERENCES users(id),
    CONSTRAINT fk_requests_approved_by FOREIGN KEY (approved_by) REFERENCES users(id),
    INDEX idx_requests_status (status),
    INDEX idx_requests_department_status (department_id, status),
    INDEX idx_requests_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE request_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL,
    requested_qty INT NOT NULL,
    ietw_recommended_qty INT,
    gsssr_approved_qty INT,
    issued_qty INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_req_items_request FOREIGN KEY (request_id) REFERENCES requests(id) ON DELETE CASCADE,
    CONSTRAINT fk_req_items_item FOREIGN KEY (item_id) REFERENCES items(id),
    CONSTRAINT uk_req_items_request_item UNIQUE (request_id, item_id),
    INDEX idx_req_items_request (request_id),
    INDEX idx_req_items_item (item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE invoices (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    uploaded_by BIGINT NOT NULL,
    uploaded_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_invoices_request FOREIGN KEY (request_id) REFERENCES requests(id),
    CONSTRAINT fk_invoices_uploaded_by FOREIGN KEY (uploaded_by) REFERENCES users(id),
    INDEX idx_invoices_request (request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
