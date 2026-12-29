#include <jni.h>
#include <cstdint>
#include <cstring>
#include <cstdio>
#include <cstdlib>
#include <fcntl.h>
#include <unistd.h>
#include <sys/stat.h>

namespace {

// -----------------------------------------------------------------------------
// Compile-time XOR string obfuscation (zero plaintext security strings in .so)
// -----------------------------------------------------------------------------
template <size_t N, uint8_t K>
struct ObfStr {
    char data[N];
    constexpr ObfStr(const char (&str)[N]) : data{} {
        for (size_t i = 0; i < N; ++i) {
            data[i] = static_cast<char>(str[i] ^ static_cast<uint8_t>(K + i * 13));
        }
    }
    void decrypt(char* out) const {
        for (size_t i = 0; i < N; ++i) {
            out[i] = static_cast<char>(data[i] ^ static_cast<uint8_t>(K + i * 13));
        }
    }
};

#define DECRYPT_LOCAL(var, literal, key) \
    constexpr ObfStr<sizeof(literal), key> _obf_##var(literal); \
    char var[sizeof(literal)]; \
    _obf_##var.decrypt(var)

inline void secure_zero(void* ptr, size_t len) {
    volatile uint8_t* p = static_cast<volatile uint8_t*>(ptr);
    while (len--) *p++ = 0;
}

// -----------------------------------------------------------------------------
// Compact Self-Contained SHA-256 (Zero External Library Bloat)
// -----------------------------------------------------------------------------
struct Sha256Ctx {
    uint32_t state[8];
    uint64_t bitlen;
    uint8_t data[64];
    size_t datalen;
};

static const uint32_t K256[64] = {
    0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
    0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
    0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
    0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
    0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
    0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
    0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
    0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2
};

inline uint32_t rotr(uint32_t x, uint32_t n) { return (x >> n) | (x << (32 - n)); }

void sha256_transform(Sha256Ctx* ctx) {
    uint32_t m[64];
    for (int i = 0; i < 16; ++i) {
        m[i] = (uint32_t(ctx->data[i * 4]) << 24) |
               (uint32_t(ctx->data[i * 4 + 1]) << 16) |
               (uint32_t(ctx->data[i * 4 + 2]) << 8) |
               (uint32_t(ctx->data[i * 4 + 3]));
    }
    for (int i = 16; i < 64; ++i) {
        uint32_t s0 = rotr(m[i - 15], 7) ^ rotr(m[i - 15], 18) ^ (m[i - 15] >> 3);
        uint32_t s1 = rotr(m[i - 2], 17) ^ rotr(m[i - 2], 19) ^ (m[i - 2] >> 10);
        m[i] = m[i - 16] + s0 + m[i - 7] + s1;
    }
    uint32_t a=ctx->state[0], b=ctx->state[1], c=ctx->state[2], d=ctx->state[3];
    uint32_t e=ctx->state[4], f=ctx->state[5], g=ctx->state[6], h=ctx->state[7];
    for (int i = 0; i < 64; ++i) {
        uint32_t S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
        uint32_t ch = (e & f) ^ ((~e) & g);
        uint32_t temp1 = h + S1 + ch + K256[i] + m[i];
        uint32_t S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
        uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
        uint32_t temp2 = S0 + maj;
        h = g; g = f; f = e; e = d + temp1;
        d = c; c = b; b = a; a = temp1 + temp2;
    }
    ctx->state[0] += a; ctx->state[1] += b; ctx->state[2] += c; ctx->state[3] += d;
    ctx->state[4] += e; ctx->state[5] += f; ctx->state[6] += g; ctx->state[7] += h;
}

void sha256_compute(const uint8_t* input, size_t len, uint8_t out[32]) {
    Sha256Ctx ctx{};
    ctx.state[0]=0x6a09e667; ctx.state[1]=0xbb67ae85; ctx.state[2]=0x3c6ef372; ctx.state[3]=0xa54ff53a;
    ctx.state[4]=0x510e527f; ctx.state[5]=0x9b05688c; ctx.state[6]=0x1f83d9ab; ctx.state[7]=0x5be0cd19;
    for (size_t i = 0; i < len; ++i) {
        ctx.data[ctx.datalen++] = input[i];
        if (ctx.datalen == 64) {
            sha256_transform(&ctx);
            ctx.bitlen += 512;
            ctx.datalen = 0;
        }
    }
    size_t i = ctx.datalen;
    ctx.data[i++] = 0x80;
    if (i > 56) {
        while (i < 64) ctx.data[i++] = 0x00;
        sha256_transform(&ctx);
        i = 0;
    }
    while (i < 56) ctx.data[i++] = 0x00;
    ctx.bitlen += ctx.datalen * 8ULL;
    for (int j = 7; j >= 0; --j) {
        ctx.data[56 + (7 - j)] = static_cast<uint8_t>((ctx.bitlen >> (j * 8)) & 0xFF);
    }
    sha256_transform(&ctx);
    for (int j = 0; j < 8; ++j) {
        out[j*4 + 0] = static_cast<uint8_t>((ctx.state[j] >> 24) & 0xFF);
        out[j*4 + 1] = static_cast<uint8_t>((ctx.state[j] >> 16) & 0xFF);
        out[j*4 + 2] = static_cast<uint8_t>((ctx.state[j] >> 8) & 0xFF);
        out[j*4 + 3] = static_cast<uint8_t>((ctx.state[j]) & 0xFF);
    }
}

// -----------------------------------------------------------------------------
// 1. Anti-Debug Check (/proc/self/status -> TracerPid)
// -----------------------------------------------------------------------------
bool detect_debugger() {
    DECRYPT_LOCAL(path, "/proc/self/status", 0x3A);
    DECRYPT_LOCAL(key, "TracerPid:", 0x51);
    int fd = open(path, O_RDONLY);
    secure_zero(path, sizeof(path));
    if (fd < 0) return false;
    char buf[4096];
    ssize_t n = read(fd, buf, sizeof(buf) - 1);
    close(fd);
    if (n <= 0) {
        secure_zero(key, sizeof(key));
        return false;
    }
    buf[n] = '\0';
    const char* p = strstr(buf, key);
    secure_zero(key, sizeof(key));
    if (!p) return false;
    p += 10;
    while (*p == ' ' || *p == '\t') ++p;
    int pid = atoi(p);
    return pid > 0;
}

// -----------------------------------------------------------------------------
// 2. Anti-Hook / Injection Scan (/proc/self/maps) + Locate base.apk path
// -----------------------------------------------------------------------------
bool scan_maps_and_find_apk(char* apk_path_out, size_t apk_path_cap) {
    DECRYPT_LOCAL(maps_path, "/proc/self/maps", 0x47);
    DECRYPT_LOCAL(tok_frida, "frida", 0x2B);
    DECRYPT_LOCAL(tok_xposed, "xposed", 0x63);
    DECRYPT_LOCAL(tok_lsposed, "lsposed", 0x1F);
    DECRYPT_LOCAL(tok_base_apk, "base.apk", 0x72);
    DECRYPT_LOCAL(tok_pkg, "com.suprastudios.geostamp", 0x29);

    if (apk_path_out && apk_path_cap > 0) apk_path_out[0] = '\0';
    bool hook_found = false;

    FILE* fp = fopen(maps_path, "r");
    secure_zero(maps_path, sizeof(maps_path));
    if (!fp) {
        secure_zero(tok_frida, sizeof(tok_frida));
        secure_zero(tok_xposed, sizeof(tok_xposed));
        secure_zero(tok_lsposed, sizeof(tok_lsposed));
        secure_zero(tok_base_apk, sizeof(tok_base_apk));
        secure_zero(tok_pkg, sizeof(tok_pkg));
        return false;
    }

    char line[1024];
    while (fgets(line, sizeof(line), fp)) {
        if (strstr(line, tok_frida) || strstr(line, tok_xposed) || strstr(line, tok_lsposed)) {
            hook_found = true;
        }
        if (apk_path_out && apk_path_out[0] == '\0' && strstr(line, tok_base_apk) && strstr(line, tok_pkg)) {
            const char* slash = strchr(line, '/');
            if (slash) {
                size_t len = strlen(slash);
                while (len > 0 && (slash[len - 1] == '\n' || slash[len - 1] == '\r')) --len;
                if (len > 0 && len < apk_path_cap) {
                    memcpy(apk_path_out, slash, len);
                    apk_path_out[len] = '\0';
                }
            }
        }
    }
    fclose(fp);
    secure_zero(tok_frida, sizeof(tok_frida));
    secure_zero(tok_xposed, sizeof(tok_xposed));
    secure_zero(tok_lsposed, sizeof(tok_lsposed));
    secure_zero(tok_base_apk, sizeof(tok_base_apk));
    secure_zero(tok_pkg, sizeof(tok_pkg));
    return hook_found;
}

// -----------------------------------------------------------------------------
// 3. Native APK Signature Scheme v2/v3 Cert SHA-256 Verification
// -----------------------------------------------------------------------------
inline uint32_t read_u32_le(const uint8_t* p) {
    return uint32_t(p[0]) | (uint32_t(p[1]) << 8) | (uint32_t(p[2]) << 16) | (uint32_t(p[3]) << 24);
}
inline uint64_t read_u64_le(const uint8_t* p) {
    return uint64_t(read_u32_le(p)) | (uint64_t(read_u32_le(p + 4)) << 32);
}

bool verify_apk_v2_v3_cert(const char* apk_path) {
    DECRYPT_LOCAL(expected_hex, EXPECTED_CERT_SHA256, 0x5D);
    size_t exp_len = strlen(expected_hex);
    if (exp_len != 64) {
        // Local debug build without release cert hash configured
        secure_zero(expected_hex, sizeof(expected_hex));
        return true;
    }
    if (!apk_path || apk_path[0] == '\0') {
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    int fd = open(apk_path, O_RDONLY);
    if (fd < 0) {
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    struct stat st{};
    if (fstat(fd, &st) != 0 || st.st_size < 64) {
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    // Locate ZIP EOCD (0x06054b50) within last 65557 bytes
    size_t tail_size = st.st_size < 65557 ? static_cast<size_t>(st.st_size) : 65557;
    uint8_t* tail = static_cast<uint8_t*>(malloc(tail_size));
    if (!tail) {
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }
    if (pread(fd, tail, tail_size, st.st_size - static_cast<off_t>(tail_size)) != static_cast<ssize_t>(tail_size)) {
        free(tail);
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    int64_t eocd_pos = -1;
    for (int64_t i = static_cast<int64_t>(tail_size) - 22; i >= 0; --i) {
        if (tail[i] == 0x50 && tail[i+1] == 0x4b && tail[i+2] == 0x05 && tail[i+3] == 0x06) {
            eocd_pos = i;
            break;
        }
    }
    if (eocd_pos < 0) {
        free(tail);
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    uint32_t cd_offset = read_u32_le(tail + eocd_pos + 16);
    free(tail);

    if (cd_offset < 32 || cd_offset > static_cast<uint64_t>(st.st_size)) {
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    // Check APK Signing Block magic right before Central Directory: "APK Sig Block 42"
    uint8_t footer[24];
    if (pread(fd, footer, 24, static_cast<off_t>(cd_offset) - 24) != 24) {
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }
    DECRYPT_LOCAL(magic, "APK Sig Block 42", 0x33);
    bool magic_ok = (memcmp(footer + 8, magic, 16) == 0);
    secure_zero(magic, sizeof(magic));
    if (!magic_ok) {
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    uint64_t block_size = read_u64_le(footer);
    if (block_size < 24 || block_size > 2 * 1024 * 1024 || block_size + 8 > cd_offset) {
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    size_t pairs_len = static_cast<size_t>(block_size - 24);
    uint8_t* block = static_cast<uint8_t*>(malloc(pairs_len));
    if (!block) {
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }

    off_t pairs_off = static_cast<off_t>(cd_offset - block_size);
    if (pread(fd, block, pairs_len, pairs_off) != static_cast<ssize_t>(pairs_len)) {
        free(block);
        close(fd);
        secure_zero(expected_hex, sizeof(expected_hex));
        return false;
    }
    close(fd);

    bool matched = false;
    size_t pos = 0;
    while (pos + 12 <= pairs_len && !matched) {
        uint64_t pair_len = read_u64_le(block + pos);
        pos += 8;
        if (pair_len < 4 || pos + pair_len > pairs_len) break;
        uint32_t id = read_u32_le(block + pos);
        const uint8_t* val = block + pos + 4;
        size_t val_len = static_cast<size_t>(pair_len - 4);
        pos += static_cast<size_t>(pair_len);

        // v2 (0x7109871a) or v3 (0xf05368c0) signature block
        if ((id == 0x7109871au || id == 0xf05368c0u) && val_len > 16) {
            // signers -> signer -> signed_data -> (digests, certificates) -> cert[0]
            uint32_t signers_len = read_u32_le(val);
            if (4 + signers_len <= val_len && signers_len >= 8) {
                const uint8_t* signer = val + 4;
                uint32_t signer_len = read_u32_le(signer);
                if (4 + signer_len <= signers_len && signer_len >= 8) {
                    const uint8_t* signed_data = signer + 4;
                    uint32_t sd_len = read_u32_le(signed_data);
                    if (4 + sd_len <= signer_len && sd_len >= 12) {
                        const uint8_t* sd = signed_data + 4;
                        uint32_t digests_len = read_u32_le(sd);
                        size_t cert_off = 4 + digests_len;
                        if (cert_off + 8 <= sd_len) {
                            uint32_t certs_len = read_u32_le(sd + cert_off);
                            if (cert_off + 4 + certs_len <= sd_len && certs_len >= 8) {
                                uint32_t cert0_len = read_u32_le(sd + cert_off + 4);
                                if (cert_off + 8 + cert0_len <= sd_len) {
                                    uint8_t digest[32];
                                    sha256_compute(sd + cert_off + 8, cert0_len, digest);
                                    char hex[65];
                                    static const char* lut = "0123456789abcdef";
                                    for (int k = 0; k < 32; ++k) {
                                        hex[k*2] = lut[(digest[k] >> 4) & 0xF];
                                        hex[k*2 + 1] = lut[digest[k] & 0xF];
                                    }
                                    hex[64] = '\0';
                                    uint8_t diff = 0;
                                    for (int k = 0; k < 64; ++k) {
                                        diff |= static_cast<uint8_t>(hex[k] ^ expected_hex[k]);
                                    }
                                    if (diff == 0) matched = true;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    free(block);
    secure_zero(expected_hex, sizeof(expected_hex));
    return matched;
}

jint nativeCheckIntegrity(JNIEnv*, jclass) {
    char apk_path[512];
    bool hooked = scan_maps_and_find_apk(apk_path, sizeof(apk_path));
    bool debugged = detect_debugger();
    bool sig_ok = verify_apk_v2_v3_cert(apk_path);

    // Return bitmask: 0 = clean, bit 0 = sig tamper, bit 1 = hook, bit 2 = debugger
    jint flags = 0;
    if (!sig_ok) flags |= 1;
    if (hooked) flags |= 2;
    if (debugged) flags |= 4;
    return flags;
}

} // namespace

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK || !env) {
        return JNI_ERR;
    }

    DECRYPT_LOCAL(cls_name, "com/suprastudios/geostamp/security/ShieldBridge", 0x41);
    jclass cls = env->FindClass(cls_name);
    secure_zero(cls_name, sizeof(cls_name));
    if (!cls) return JNI_ERR;

    DECRYPT_LOCAL(m_name, "nativeAudit", 0x22);
    DECRYPT_LOCAL(m_sig, "()I", 0x19);
    JNINativeMethod methods[] = {
        { m_name, m_sig, reinterpret_cast<void*>(nativeCheckIntegrity) }
    };
    jint rc = env->RegisterNatives(cls, methods, 1);
    secure_zero(m_name, sizeof(m_name));
    secure_zero(m_sig, sizeof(m_sig));
    return (rc == JNI_OK) ? JNI_VERSION_1_6 : JNI_ERR;
}
