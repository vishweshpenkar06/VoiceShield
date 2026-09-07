UPDATE users SET password_hash = '$2a$12$6IUk5OjnMRp7FQpoMmmNXeZYptaDhj92tt7OLZkG2tTnZbeONyu.2' WHERE email = 'admin@voiceshield.local';
UPDATE users SET password_hash = '$2a$12$bX8nF1igxiKxwARJMqWH.eYL79JoCRXCZ.KBVBblPIX7teXjCll66' WHERE email = 'operator@voiceshield.local';
SELECT email, password_hash FROM users;
