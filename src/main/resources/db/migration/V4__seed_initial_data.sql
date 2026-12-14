-- Seed Departments (1 special ADMIN department + 2 sample academic departments)
INSERT INTO departments (name, code, is_admin_department) VALUES
('Central Administration', 'ADMIN', TRUE),
('Computer Science and Engineering', 'CSE', FALSE),
('Electronics and Communication Engineering', 'ECE', FALSE);

-- Seed Sample Users (default password for all sample accounts: "Password@123" BCrypt-hashed)
INSERT INTO users (username, password_hash, full_name, email, role, status, department_id) VALUES
('dept_cse', '$2a$10$zWQsm70gF0mxfczf04w/W.qhv4do27Qit26JaDksurOhldBBAMVJ.', 'CSE Department Coordinator', 'cse.stock@college.edu', 'DEPARTMENT', 'ACTIVE', (SELECT id FROM departments WHERE code = 'CSE')),
('ietw_admin', '$2a$10$zWQsm70gF0mxfczf04w/W.qhv4do27Qit26JaDksurOhldBBAMVJ.', 'IETW Store Officer', 'ietw@college.edu', 'IETW', 'ACTIVE', (SELECT id FROM departments WHERE code = 'ADMIN')),
('gsssr_admin', '$2a$10$zWQsm70gF0mxfczf04w/W.qhv4do27Qit26JaDksurOhldBBAMVJ.', 'GSSSR Super Admin', 'gsssr@college.edu', 'GSSSR', 'ACTIVE', (SELECT id FROM departments WHERE code = 'ADMIN'));

-- Seed Categories
INSERT INTO categories (name, code) VALUES
('Stationery', 'STAT'),
('Lab Consumables', 'LAB'),
('Electronics', 'ELEC');

-- Seed Sample Items
INSERT INTO items (code, name, category_id, quantity, unit, price, min_stock, location, description, active, version) VALUES
('STAT-001', 'A4 Printing Paper Ream (500 Sheets)', (SELECT id FROM categories WHERE code = 'STAT'), 120, 'Ream', 280.00, 25, 'Rack A-1', '80 GSM white A4 copier paper', TRUE, 0),
('STAT-002', 'Whiteboard Marker Pack (Black)', (SELECT id FROM categories WHERE code = 'STAT'), 60, 'Box', 180.00, 15, 'Rack A-2', 'Pack of 10 refillable markers', TRUE, 0),
('LAB-001', 'Soldering Lead Wire (250g)', (SELECT id FROM categories WHERE code = 'LAB'), 40, 'Spool', 350.00, 10, 'Rack B-1', '60/40 rosin core soldering wire', TRUE, 0),
('ELEC-001', 'USB-C to HDMI Adapter', (SELECT id FROM categories WHERE code = 'ELEC'), 25, 'Piece', 850.00, 5, 'Cabinet C-1', '4K 60Hz display adapter for seminar halls', TRUE, 0);
