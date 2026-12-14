-- ==============================================================================
-- Banking Transaction System: V4 Update Seeded Customer Names to Indian Names
-- Preserves login usernames while updating customer display names & emails
-- ==============================================================================

UPDATE customers
SET first_name = 'Aarav',
    last_name  = 'Sharma',
    email      = 'aarav.sharma@bank.internal'
WHERE customer_number = 'CUST1001';

UPDATE customers
SET first_name = 'Priya',
    last_name  = 'Patel',
    email      = 'priya.patel@bank.internal'
WHERE customer_number = 'CUST1002';
