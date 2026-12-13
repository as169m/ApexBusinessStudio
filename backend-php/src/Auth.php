<?php
declare(strict_types=1);

namespace Apex;

use PDO;
use Throwable;

final class Auth
{
    private const MAX_FAILED_ATTEMPTS = 10;
    private const RATE_WINDOW_MS = 900000; // 15 minutes

    /** @var array<string, list<string>> */
    private const ROLE_PERMISSIONS = [
        'Super Admin' => ['crm_write', 'projects_write', 'finance_read', 'finance_write', 'infra_write', 'data_export', 'settings_manage'],
        'Company Admin' => ['crm_write', 'projects_write', 'finance_read', 'finance_write', 'infra_write', 'data_export', 'settings_manage'],
        'Project Manager' => ['crm_write', 'projects_write', 'finance_read', 'data_export'],
        'Developer' => ['projects_write', 'infra_write'],
        'DevOps / Server Admin' => ['projects_write', 'infra_write', 'data_export'],
        'Sales / CRM Executive' => ['crm_write', 'finance_read'],
        'Accountant / Finance Manager' => ['finance_read', 'finance_write', 'data_export'],
        'Marketing Manager' => ['crm_write', 'data_export'],
        'Support Executive' => ['crm_write', 'projects_write'],
        'Client Viewer' => ['finance_read'],
    ];

    /**
     * One-time secure first-run admin bootstrap.
     * Atomically locks itself once the first user exists in the database.
     */
    public static function setupFirstAdmin(array $body): never
    {
        $configuredKey = Env::get('BOOTSTRAP_SETUP_KEY', '');
        if ($configuredKey !== '') {
            $providedKey = (string) ($body['setup_key'] ?? '');
            if (!hash_equals($configuredKey, $providedKey)) {
                Http::error('Invalid setup_key.', 403, 'FORBIDDEN');
            }
        }

        $fullName = trim((string) ($body['full_name'] ?? ''));
        $email = strtolower(trim((string) ($body['email'] ?? '')));
        $password = (string) ($body['password'] ?? '');
        $companyName = trim((string) ($body['company_name'] ?? 'Apex Business Studio'));

        if ($fullName === '' || !filter_var($email, FILTER_VALIDATE_EMAIL)) {
            Http::error('Valid full_name and email are required.', 422, 'VALIDATION_ERROR');
        }
        if (strlen($password) < 10) {
            Http::error('Password must be at least 10 characters.', 422, 'WEAK_PASSWORD');
        }

        $pdo = Database::pdo();
        $pdo->beginTransaction();
        try {
            $count = (int) $pdo->query('SELECT COUNT(*) FROM users FOR UPDATE')->fetchColumn();
            if ($count > 0) {
                $pdo->rollBack();
                Http::error('Initial admin setup is already completed and locked.', 409, 'ALREADY_INITIALIZED');
            }

            $now = Http::nowMs();
            $userId = Http::uuidV4();
            $hash = password_hash($password, PASSWORD_DEFAULT);

            $stmt = $pdo->prepare(
                'INSERT INTO users (id, full_name, email, password_hash, role, is_active, created_at, updated_at)
                 VALUES (:id, :full_name, :email, :password_hash, :role, 1, :created_at, :updated_at)'
            );
            $stmt->execute([
                ':id' => $userId,
                ':full_name' => $fullName,
                ':email' => $email,
                ':password_hash' => $hash,
                ':role' => 'Super Admin',
                ':created_at' => $now,
                ':updated_at' => $now,
            ]);

            $companyId = Http::uuidV4();
            $compStmt = $pdo->prepare(
                'INSERT INTO companies (id, owner_user_id, name, brand_name, created_at, updated_at)
                 VALUES (:id, :owner_user_id, :name, :brand_name, :created_at, :updated_at)'
            );
            $compStmt->execute([
                ':id' => $companyId,
                ':owner_user_id' => $userId,
                ':name' => $companyName !== '' ? $companyName : 'Apex Business Studio',
                ':brand_name' => $companyName !== '' ? $companyName : 'Apex Studio',
                ':created_at' => $now,
                ':updated_at' => $now,
            ]);

            $token = self::issueToken($pdo, $userId, 'Initial Admin Setup');
            $pdo->commit();

            Http::json([
                'ok' => true,
                'user' => [
                    'id' => $userId,
                    'full_name' => $fullName,
                    'email' => $email,
                    'role' => 'Super Admin',
                    'permissions' => self::permissionsFor('Super Admin'),
                ],
                'default_company_id' => $companyId,
                'token' => $token['plain'],
                'expires_at' => $token['expires_at'],
            ], 201);
        } catch (Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            error_log('[ApexAuth] Setup failed: ' . $e->getMessage());
            Http::error('Failed to complete admin setup.', 500, 'SERVER_ERROR');
        }
    }

    public static function login(array $body): never
    {
        $email = strtolower(trim((string) ($body['email'] ?? '')));
        $password = (string) ($body['password'] ?? '');
        $device = substr(trim((string) ($body['device_name'] ?? 'Android App')), 0, 120);

        if (!filter_var($email, FILTER_VALIDATE_EMAIL) || $password === '') {
            Http::error('Valid email and password are required.', 422, 'VALIDATION_ERROR');
        }

        $pdo = Database::pdo();
        $ip = Http::clientIp();
        $now = Http::nowMs();
        $windowStart = $now - self::RATE_WINDOW_MS;

        // Check brute-force throttle
        $checkStmt = $pdo->prepare(
            'SELECT COUNT(*) FROM login_attempts WHERE (email = :email OR ip_address = :ip) AND attempted_at >= :since'
        );
        $checkStmt->execute([':email' => $email, ':ip' => $ip, ':since' => $windowStart]);
        if ((int) $checkStmt->fetchColumn() >= self::MAX_FAILED_ATTEMPTS) {
            Http::error('Too many failed sign-in attempts. Please wait 15 minutes and try again.', 429, 'RATE_LIMITED');
        }

        $userStmt = $pdo->prepare(
            'SELECT id, full_name, email, password_hash, role, is_active FROM users WHERE email = :email LIMIT 1'
        );
        $userStmt->execute([':email' => $email]);
        $user = $userStmt->fetch();

        if (!is_array($user) || (int) $user['is_active'] !== 1 || !password_verify($password, (string) $user['password_hash'])) {
            $logFail = $pdo->prepare(
                'INSERT INTO login_attempts (email, ip_address, attempted_at) VALUES (:email, :ip, :ts)'
            );
            $logFail->execute([':email' => $email, ':ip' => $ip, ':ts' => $now]);
            Http::error('Invalid email or password.', 401, 'INVALID_CREDENTIALS');
        }

        // Clear recent failed attempts for this user & issue new token
        $clearStmt = $pdo->prepare('DELETE FROM login_attempts WHERE email = :email AND ip_address = :ip');
        $clearStmt->execute([':email' => $email, ':ip' => $ip]);

        $token = self::issueToken($pdo, (string) $user['id'], $device !== '' ? $device : 'Android App');
        $role = (string) $user['role'];

        Http::json([
            'ok' => true,
            'user' => [
                'id' => $user['id'],
                'full_name' => $user['full_name'],
                'email' => $user['email'],
                'role' => $role,
                'permissions' => self::permissionsFor($role),
            ],
            'token' => $token['plain'],
            'expires_at' => $token['expires_at'],
        ]);
    }

    /** @return array<string, mixed> */
    public static function requireUser(): array
    {
        $plain = Http::bearerToken();
        if ($plain === null) {
            Http::error('Missing or invalid Authorization Bearer token.', 401, 'UNAUTHORIZED');
        }

        $hash = hash('sha256', $plain);
        $now = Http::nowMs();
        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            'SELECT u.id, u.full_name, u.email, u.role, u.is_active, t.id AS token_id
             FROM api_tokens t
             INNER JOIN users u ON u.id = t.user_id
             WHERE t.token_hash = :hash
               AND t.revoked_at IS NULL
               AND t.expires_at > :now
             LIMIT 1'
        );
        $stmt->execute([':hash' => $hash, ':now' => $now]);
        $row = $stmt->fetch();

        if (!is_array($row) || (int) $row['is_active'] !== 1) {
            Http::error('Session token is expired or revoked.', 401, 'UNAUTHORIZED');
        }

        $row['permissions'] = self::permissionsFor((string) $row['role']);
        return $row;
    }

    public static function logout(array $user): never
    {
        $pdo = Database::pdo();
        $stmt = $pdo->prepare('UPDATE api_tokens SET revoked_at = :now WHERE id = :tid');
        $stmt->execute([':now' => Http::nowMs(), ':tid' => (string) $user['token_id']]);
        Http::json(['ok' => true, 'message' => 'Signed out successfully.']);
    }

    public static function createUser(array $actor, array $body): never
    {
        self::requirePermission($actor, 'settings_manage');

        $fullName = trim((string) ($body['full_name'] ?? ''));
        $email = strtolower(trim((string) ($body['email'] ?? '')));
        $password = (string) ($body['password'] ?? '');
        $role = trim((string) ($body['role'] ?? 'Developer'));

        if ($fullName === '' || !filter_var($email, FILTER_VALIDATE_EMAIL)) {
            Http::error('Valid full_name and email are required.', 422, 'VALIDATION_ERROR');
        }
        if (strlen($password) < 10) {
            Http::error('Password must be at least 10 characters.', 422, 'WEAK_PASSWORD');
        }
        if (!array_key_exists($role, self::ROLE_PERMISSIONS)) {
            Http::error('Invalid role specified.', 422, 'INVALID_ROLE');
        }

        $pdo = Database::pdo();
        $now = Http::nowMs();
        $id = Http::uuidV4();
        try {
            $stmt = $pdo->prepare(
                'INSERT INTO users (id, full_name, email, password_hash, role, is_active, created_at, updated_at)
                 VALUES (:id, :full_name, :email, :password_hash, :role, 1, :created_at, :updated_at)'
            );
            $stmt->execute([
                ':id' => $id,
                ':full_name' => $fullName,
                ':email' => $email,
                ':password_hash' => password_hash($password, PASSWORD_DEFAULT),
                ':role' => $role,
                ':created_at' => $now,
                ':updated_at' => $now,
            ]);
        } catch (Throwable $e) {
            Http::error('A user with this email already exists.', 409, 'DUPLICATE_EMAIL');
        }

        Http::json([
            'ok' => true,
            'user' => [
                'id' => $id,
                'full_name' => $fullName,
                'email' => $email,
                'role' => $role,
                'permissions' => self::permissionsFor($role),
            ],
        ], 201);
    }

    public static function requirePermission(array $user, string $permission): void
    {
        $perms = $user['permissions'] ?? [];
        if (!is_array($perms) || !in_array($permission, $perms, true)) {
            Http::error("Access denied: role '{$user['role']}' lacks '$permission'.", 403, 'FORBIDDEN');
        }
    }

    /**
     * Enforces multi-company ownership/access check before reading or mutating any company record.
     */
    public static function requireCompanyAccess(array $user, string $companyId): void
    {
        if (!Http::isValidUuidOrId($companyId)) {
            Http::error('Valid company_id is required.', 422, 'INVALID_COMPANY_ID');
        }
        $pdo = Database::pdo();
        $stmt = $pdo->prepare('SELECT id, owner_user_id FROM companies WHERE id = :id LIMIT 1');
        $stmt->execute([':id' => $companyId]);
        $company = $stmt->fetch();
        if (!is_array($company)) {
            Http::error('Company profile not found.', 404, 'COMPANY_NOT_FOUND');
        }
        $role = (string) ($user['role'] ?? '');
        $ownerId = $company['owner_user_id'] ?? null;
        if ($role !== 'Super Admin' && $role !== 'Company Admin' && $ownerId !== null && $ownerId !== $user['id']) {
            // Team roles can access companies created by workspace admins
            $ownerStmt = $pdo->prepare('SELECT role FROM users WHERE id = :uid LIMIT 1');
            $ownerStmt->execute([':uid' => (string) $ownerId]);
            $ownerRole = (string) ($ownerStmt->fetchColumn() ?: '');
            if ($ownerRole !== 'Super Admin' && $ownerRole !== 'Company Admin') {
                Http::error('Forbidden company scope.', 403, 'FORBIDDEN');
            }
        }
    }

    /** @return list<string> */
    public static function permissionsFor(string $role): array
    {
        return self::ROLE_PERMISSIONS[$role] ?? ['finance_read'];
    }

    /** @return array{plain: string, expires_at: int} */
    private static function issueToken(PDO $pdo, string $userId, string $deviceName): array
    {
        $plain = bin2hex(random_bytes(32));
        $hash = hash('sha256', $plain);
        $now = Http::nowMs();
        $ttlDays = max(1, min(365, Env::getInt('TOKEN_TTL_DAYS', 30)));
        $expiresAt = $now + ($ttlDays * 86400 * 1000);

        $stmt = $pdo->prepare(
            'INSERT INTO api_tokens (id, user_id, token_hash, device_name, expires_at, created_at)
             VALUES (:id, :user_id, :token_hash, :device_name, :expires_at, :created_at)'
        );
        $stmt->execute([
            ':id' => Http::uuidV4(),
            ':user_id' => $userId,
            ':token_hash' => $hash,
            ':device_name' => $deviceName,
            ':expires_at' => $expiresAt,
            ':created_at' => $now,
        ]);

        return ['plain' => $plain, 'expires_at' => $expiresAt];
    }
}
