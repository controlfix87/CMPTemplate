import CommonCrypto
import CryptoKit
import Foundation
import Security
import SharedApp

/// Same bytes as JcaBackupCrypto on Android: a backup made on one platform opens on the other.
/// Proven by the PBKDF2 known-answer vectors in SKILL.md (Testing) and one cross-platform restore.
final class BackupCryptoBridge: NSObject, IosCryptoBridge {
    func randomBytes(size: Int32) -> Data {
        var data = Data(count: Int(size))
        let status = data.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault, Int(size), $0.baseAddress!) }
        precondition(status == errSecSuccess, "no secure random")
        return data
    }

    func pbkdf2(password: String, salt: Data, iterations: Int32) -> Data {
        let pw = Data(password.precomposedStringWithCanonicalMapping.utf8)
        var out = Data(count: 32)
        let status = out.withUnsafeMutableBytes { outPtr in
            salt.withUnsafeBytes { saltPtr in
                pw.withUnsafeBytes { pwPtr in
                    CCKeyDerivationPBKDF(
                        CCPBKDFAlgorithm(kCCPBKDF2),
                        pwPtr.baseAddress?.assumingMemoryBound(to: CChar.self), pw.count,
                        saltPtr.baseAddress?.assumingMemoryBound(to: UInt8.self), salt.count,
                        CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), UInt32(iterations),
                        outPtr.baseAddress?.assumingMemoryBound(to: UInt8.self), 32)
                }
            }
        }
        precondition(status == kCCSuccess, "PBKDF2 failed")
        return out
    }

    func gcmSeal(key: Data, nonce: Data, plain: Data, aad: Data) -> Data {
        // Inputs are produced by BackupCodec (32-byte key, 12-byte nonce): a failure here is a programming error.
        let box = try! AES.GCM.seal(plain, using: SymmetricKey(data: key), nonce: AES.GCM.Nonce(data: nonce), authenticating: aad)
        return box.ciphertext + box.tag
    }

    func gcmOpen(key: Data, nonce: Data, sealed: Data, aad: Data) -> Data? {
        guard key.count == 32, sealed.count >= 16, let n = try? AES.GCM.Nonce(data: nonce),
              let box = try? AES.GCM.SealedBox(nonce: n, ciphertext: sealed.prefix(sealed.count - 16), tag: sealed.suffix(16))
        else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: aad)
    }
}
