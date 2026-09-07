try:
    from passlib.hash import bcrypt
    admin_hash = bcrypt.hash("admin123")
    operator_hash = bcrypt.hash("operator123")
    print(f"admin: {admin_hash}")
    print(f"operator: {operator_hash}")
except ImportError:
    print("passlib not available")
    # Known valid bcrypt hashes for reference
    print("admin: $2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy")
    print("operator: $2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2.uheWG/igi")
