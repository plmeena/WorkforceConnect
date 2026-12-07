INSERT INTO skills(code, name, category, description) VALUES
('CUSTOMER_SERVICE', 'Customer Service', 'RETAIL', 'Assist customers, answer questions and resolve routine service issues.'),
('CASHIER', 'Cashier Operations', 'RETAIL', 'Operate point-of-sale terminals and process customer transactions.'),
('POS_OPERATION', 'Point of Sale Operation', 'RETAIL', 'Use retail point-of-sale systems, returns and payment workflows.'),
('STOCKING', 'Stocking and Replenishment', 'RETAIL', 'Restock shelves and maintain product presentation.'),
('INVENTORY', 'Inventory Handling', 'RETAIL', 'Receive, count, move and track inventory.'),
('MERCHANDISING', 'Visual Merchandising', 'RETAIL', 'Maintain displays, signage and product placement.'),
('FOOD_PREPARATION', 'Food Preparation', 'RESTAURANT', 'Prepare food according to recipes and safe handling procedures.'),
('FOOD_HANDLING', 'Food Safety and Handling', 'RESTAURANT', 'Follow food hygiene, storage and safe handling practices.'),
('SERVER', 'Table Service', 'RESTAURANT', 'Take orders and provide table service to guests.'),
('BARISTA', 'Barista', 'RESTAURANT', 'Prepare espresso-based and other café beverages.'),
('COOK', 'Cooking', 'RESTAURANT', 'Prepare menu items using commercial kitchen equipment.'),
('DISHWASHING', 'Dishwashing', 'RESTAURANT', 'Clean dishes, utensils and kitchen equipment.'),
('CLEANING', 'Cleaning and Sanitation', 'GENERAL', 'Clean and sanitize customer and staff areas.'),
('SHIFT_SUPERVISION', 'Shift Supervision', 'GENERAL', 'Coordinate staff, tasks and routine shift operations.')
ON CONFLICT (code) DO NOTHING;
