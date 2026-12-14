CREATE TABLE departments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    code VARCHAR(20) NOT NULL,
    is_admin_department BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_departments_name UNIQUE (name),
    CONSTRAINT uk_departments_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(120) NOT NULL,
    role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    department_id BIGINT NOT NULL,
    CONSTRAINT uk_users_username UNIQUE (username),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments(id),
    INDEX idx_users_role (role),
    INDEX idx_users_department (department_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE categories (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    code VARCHAR(30) NOT NULL,
    CONSTRAINT uk_categories_name UNIQUE (name),
    CONSTRAINT uk_categories_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(150) NOT NULL,
    category_id BIGINT NOT NULL,
    quantity INT NOT NULL DEFAULT 0,
    unit VARCHAR(30) NOT NULL,
    price DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    min_stock INT NOT NULL DEFAULT 0,
    location VARCHAR(100),
    description TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_items_code UNIQUE (code),
    CONSTRAINT fk_items_category FOREIGN KEY (category_id) REFERENCES categories(id),
    CONSTRAINT chk_items_quantity_non_negative CHECK (quantity >= 0),
    CONSTRAINT chk_items_min_stock_non_negative CHECK (min_stock >= 0),
    INDEX idx_items_category (category_id),
    INDEX idx_items_active (active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE stock_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL,
    type VARCHAR(20) NOT NULL,
    quantity INT NOT NULL,
    qty_before INT NOT NULL,
    qty_after INT NOT NULL,
    remarks VARCHAR(500),
    created_by BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_stock_tx_item FOREIGN KEY (item_id) REFERENCES items(id),
    CONSTRAINT fk_stock_tx_created_by FOREIGN KEY (created_by) REFERENCES users(id),
    INDEX idx_stock_tx_item_created (item_id, created_at),
    INDEX idx_stock_tx_type (type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE stock_book (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL,
    transaction_id BIGINT NOT NULL,
    inward_qty INT NOT NULL DEFAULT 0,
    outward_qty INT NOT NULL DEFAULT 0,
    balance INT NOT NULL,
    entry_date DATETIME(6) NOT NULL,
    CONSTRAINT uk_stock_book_transaction UNIQUE (transaction_id),
    CONSTRAINT fk_stock_book_item FOREIGN KEY (item_id) REFERENCES items(id),
    CONSTRAINT fk_stock_book_transaction FOREIGN KEY (transaction_id) REFERENCES stock_transactions(id),
    INDEX idx_stock_book_item_date (item_id, entry_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE department_inventory (
    department_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL,
    quantity INT NOT NULL DEFAULT 0,
    PRIMARY KEY (department_id, item_id),
    CONSTRAINT fk_dept_inv_department FOREIGN KEY (department_id) REFERENCES departments(id),
    CONSTRAINT fk_dept_inv_item FOREIGN KEY (item_id) REFERENCES items(id),
    CONSTRAINT chk_dept_inv_quantity_non_negative CHECK (quantity >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
