<?php
declare(strict_types=1);

require_once __DIR__ . '/../src/Env.php';
require_once __DIR__ . '/../src/Http.php';
require_once __DIR__ . '/../src/Database.php';
require_once __DIR__ . '/../src/Auth.php';
require_once __DIR__ . '/../src/SchemaRegistry.php';
require_once __DIR__ . '/../src/CrudController.php';
require_once __DIR__ . '/../src/SyncBackupController.php';
require_once __DIR__ . '/../src/InvoiceStudioController.php';

use Apex\Auth;
use Apex\CrudController;
use Apex\Database;
use Apex\Env;
use Apex\Http;
use Apex\InvoiceStudioController;
use Apex\SyncBackupController;

Env::load(__DIR__ . '/../.env');
date_default_timezone_set(Env::get('APP_TIMEZONE', 'Asia/Kolkata'));
Http::sendSecurityAndCorsHeaders();

$method = strtoupper((string) ($_SERVER['REQUEST_METHOD'] ?? 'GET'));
if ($method === 'OPTIONS') {
    http_response_code(204);
    exit;
}

// Parse route path cleanly whether deployed at domain root or a subdirectory (e.g. /apex-api/api/v1/...)
$rawPath = parse_url((string) ($_SERVER['REQUEST_URI'] ?? '/'), PHP_URL_PATH) ?: '/';
$route = $rawPath;
$v1Pos = strpos($rawPath, '/api/v1');
if ($v1Pos !== false) {
    $route = substr($rawPath, $v1Pos + 7);
} else {
    $scriptDir = rtrim(str_replace('\\', '/', dirname((string) ($_SERVER['SCRIPT_NAME'] ?? ''))), '/');
    if ($scriptDir !== '' && $scriptDir !== '/' && str_starts_with($rawPath, $scriptDir)) {
        $route = substr($rawPath, strlen($scriptDir));
    }
}
$route = '/' . trim((string) $route, '/');
$segments = $route === '/' ? [] : explode('/', trim($route, '/'));

try {
    // 1. Public Health Endpoint (compatible with Android Settings -> "Test & Sync")
    if ($method === 'GET' && ($route === '/' || $route === '/health')) {
        $dbHealthy = false;
        try {
            Database::pdo()->query('SELECT 1');
            $dbHealthy = true;
        } catch (\Throwable) {
            $dbHealthy = false;
        }
        Http::json([
            'ok' => $dbHealthy,
            'service' => 'Apex Business Studio PHP/MySQL API',
            'version' => '1.0.0',
            'database' => $dbHealthy ? 'connected' : 'not_configured',
            'timestamp_utc' => gmdate('Y-m-d\TH:i:s\Z'),
        ], $dbHealthy ? 200 : 503);
    }

    // 2. Public Auth Endpoints (One-Time Admin Setup & Sign-In)
    if ($method === 'POST' && $route === '/auth/setup') {
        Auth::setupFirstAdmin(Http::readJsonBody());
    }
    if ($method === 'POST' && $route === '/auth/login') {
        Auth::login(Http::readJsonBody());
    }

    // 3. All routes below require a valid Bearer session token
    $user = Auth::requireUser();

    if ($method === 'GET' && $route === '/auth/me') {
        Http::json([
            'ok' => true,
            'user' => [
                'id' => $user['id'],
                'full_name' => $user['full_name'],
                'email' => $user['email'],
                'role' => $user['role'],
                'permissions' => $user['permissions'],
            ],
        ]);
    }
    if ($method === 'POST' && $route === '/auth/logout') {
        Auth::logout($user);
    }
    if ($method === 'POST' && $route === '/auth/users') {
        Auth::createUser($user, Http::readJsonBody());
    }

    // 4. Multi-Company Profiles
    if ($route === '/companies' && $method === 'GET') {
        CrudController::listCompanies($user);
    }
    if ($route === '/companies' && $method === 'POST') {
        CrudController::createCompany($user, Http::readJsonBody());
    }

    // 5. Offline Sync, Portable v4 JSON Backup & Dashboard Rollup
    if ($method === 'POST' && $route === '/sync/push') {
        SyncBackupController::push($user, Http::readJsonBody());
    }
    if ($method === 'GET' && $route === '/sync/pull') {
        $cid = trim((string) ($_GET['company_id'] ?? ''));
        SyncBackupController::pull($user, $cid);
    }
    if ($method === 'POST' && $route === '/backup/import') {
        $cid = trim((string) ($_GET['company_id'] ?? ''));
        SyncBackupController::importPortableBackup($user, $cid, Http::readJsonBody());
    }
    if ($method === 'GET' && $route === '/backup/export') {
        $cid = trim((string) ($_GET['company_id'] ?? ''));
        SyncBackupController::exportPortableBackup($user, $cid);
    }
    if ($method === 'GET' && $route === '/dashboard/summary') {
        $cid = trim((string) ($_GET['company_id'] ?? ''));
        SyncBackupController::dashboardSummary($user, $cid);
    }

    // 5b. Invoice Studio Specialized Endpoints
    if ($method === 'GET' && $route === '/templates') {
        InvoiceStudioController::listTemplates();
    }
    if ($method === 'POST' && $route === '/invoices/calculate') {
        InvoiceStudioController::calculateEndpoint($user, Http::readJsonBody());
    }
    if ($method === 'POST' && count($segments) === 3 && $segments[0] === 'invoices' && $segments[2] === 'issue') {
        $body = Http::readJsonBody();
        $cid = trim((string) ($_GET['company_id'] ?? $body['company_id'] ?? ''));
        InvoiceStudioController::issueInvoice($user, $cid, $segments[1]);
    }
    if ($method === 'POST' && count($segments) === 3 && $segments[0] === 'invoices' && $segments[2] === 'duplicate') {
        $body = Http::readJsonBody();
        $cid = trim((string) ($_GET['company_id'] ?? $body['company_id'] ?? ''));
        InvoiceStudioController::duplicateInvoice($user, $cid, $segments[1]);
    }
    if ($method === 'GET' && $route === '/reports/aging') {
        $cid = trim((string) ($_GET['company_id'] ?? ''));
        InvoiceStudioController::agingReport($user, $cid);
    }
    if ($method === 'GET' && $route === '/reports/gst-summary') {
        $cid = trim((string) ($_GET['company_id'] ?? ''));
        InvoiceStudioController::gstHsnSummary($user, $cid);
    }

    // 6. Standard Company-Scoped CRUD: /api/v1/{resource} and /api/v1/{resource}/{id}
    if (count($segments) === 1 || count($segments) === 2) {
        $resource = $segments[0];
        $recordId = $segments[1] ?? null;

        $body = in_array($method, ['POST', 'PUT', 'PATCH'], true) ? Http::readJsonBody() : [];
        $companyId = trim((string) ($_GET['company_id'] ?? $body['company_id'] ?? $body['companyId'] ?? ''));

        if ($method === 'GET' && $recordId === null) {
            CrudController::listResource($user, $resource, $companyId);
        }
        if ($method === 'GET' && $recordId !== null) {
            CrudController::getResource($user, $resource, $companyId, $recordId);
        }
        if ($method === 'POST' && $recordId === null) {
            CrudController::upsertResource($user, $resource, $companyId, $body, null);
        }
        if (($method === 'PUT' || $method === 'PATCH') && $recordId !== null) {
            CrudController::upsertResource($user, $resource, $companyId, $body, $recordId);
        }
        if ($method === 'DELETE' && $recordId !== null) {
            CrudController::deleteResource($user, $resource, $companyId, $recordId);
        }
    }

    Http::error('Endpoint not found.', 404, 'ROUTE_NOT_FOUND');
} catch (\Throwable $e) {
    error_log('[ApexAPI] Unhandled exception: ' . $e->getMessage());
    $isDev = Env::get('APP_ENV', 'production') === 'development';
    Http::error(
        $isDev ? $e->getMessage() : 'Internal server error.',
        500,
        'SERVER_ERROR'
    );
}
