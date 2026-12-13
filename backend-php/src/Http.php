<?php
declare(strict_types=1);

namespace Apex;

final class Http
{
    private const MAX_BODY_BYTES = 5242880; // 5 MB

    public static function sendSecurityAndCorsHeaders(): void
    {
        header('Content-Type: application/json; charset=utf-8');
        header('X-Content-Type-Options: nosniff');
        header('Referrer-Policy: no-referrer');
        header('Cache-Control: no-store, no-cache, must-revalidate');

        $origin = $_SERVER['HTTP_ORIGIN'] ?? '';
        $allowedRaw = Env::get('CORS_ALLOWED_ORIGINS', '');
        if ($origin !== '' && $allowedRaw !== '') {
            $allowed = array_values(array_filter(array_map('trim', explode(',', $allowedRaw))));
            if (in_array($origin, $allowed, true)) {
                header('Access-Control-Allow-Origin: ' . $origin);
                header('Vary: Origin');
                header('Access-Control-Allow-Headers: Authorization, Content-Type, Accept');
                header('Access-Control-Allow-Methods: GET, POST, PUT, PATCH, DELETE, OPTIONS');
            }
        }
    }

    /** @param array<string, mixed> $payload */
    public static function json(array $payload, int $status = 200): never
    {
        http_response_code($status);
        echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
        exit;
    }

    public static function error(string $message, int $status = 400, string $code = 'ERROR'): never
    {
        self::json([
            'ok' => false,
            'code' => $code,
            'error' => $message,
        ], $status);
    }

    /** @return array<string, mixed> */
    public static function readJsonBody(): array
    {
        $contentLength = isset($_SERVER['CONTENT_LENGTH']) ? (int) $_SERVER['CONTENT_LENGTH'] : 0;
        if ($contentLength > self::MAX_BODY_BYTES) {
            self::error('Request body exceeds 5 MB limit.', 413, 'PAYLOAD_TOO_LARGE');
        }

        $raw = file_get_contents('php://input');
        if ($raw === false || trim($raw) === '') {
            return [];
        }
        if (strlen($raw) > self::MAX_BODY_BYTES) {
            self::error('Request body exceeds 5 MB limit.', 413, 'PAYLOAD_TOO_LARGE');
        }

        $decoded = json_decode($raw, true);
        if (!is_array($decoded)) {
            self::error('Invalid JSON request payload.', 400, 'INVALID_JSON');
        }
        return $decoded;
    }

    public static function bearerToken(): ?string
    {
        $header = $_SERVER['HTTP_AUTHORIZATION']
            ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION']
            ?? '';

        if ($header === '' && function_exists('getallheaders')) {
            $headers = getallheaders();
            if (is_array($headers)) {
                foreach ($headers as $k => $v) {
                    if (strtolower((string) $k) === 'authorization') {
                        $header = (string) $v;
                        break;
                    }
                }
            }
        }

        if (preg_match('/^Bearer\s+([A-Za-z0-9._\-]{32,256})$/', trim($header), $m) === 1) {
            return $m[1];
        }
        return null;
    }

    public static function clientIp(): string
    {
        $remote = (string) ($_SERVER['REMOTE_ADDR'] ?? '0.0.0.0');
        return substr($remote, 0, 64);
    }

    public static function nowMs(): int
    {
        return (int) round(microtime(true) * 1000);
    }

    public static function uuidV4(): string
    {
        $data = random_bytes(16);
        $data[6] = chr((ord($data[6]) & 0x0f) | 0x40);
        $data[8] = chr((ord($data[8]) & 0x3f) | 0x80);
        return vsprintf('%s%s-%s-%s-%s-%s%s%s', str_split(bin2hex($data), 4));
    }

    public static function isValidUuidOrId(string $id): bool
    {
        return preg_match('/^[A-Za-z0-9_\-]{1,36}$/', $id) === 1;
    }
}
