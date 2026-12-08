import Foundation
import LocalAuthentication
import Security
import SharedApp

/// The iOS counterpart of BiometricPrompt.CryptoObject: the content key lives in a Keychain item whose access
/// control (.biometryCurrentSet) makes the Secure Enclave release it only after Face ID / Touch ID, and only for
/// the biometrics enrolled when it was stored. ThisDeviceOnly: never in iCloud Keychain or an encrypted iTunes/Finder
/// backup. NOT an LAContext.evaluatePolicy boolean: that would leave the key readable without biometrics.
///
/// The Keychain survives an uninstall, so a reinstalled app finds an old item: DriveBackupRepository.init() calls
/// remove() when its own DataStore is empty (fresh install).
final class BiometricVaultBridge: NSObject, IosVaultBridge {
    private let service = (Bundle.main.bundleIdentifier ?? "app") + ".drive-backup"
    private let account = "dek-v1"
    private let domainStateKey = "drive_backup_bio_domain_state"

    func isAvailable() -> Bool {
        var error: NSError?
        return LAContext().canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error)
    }

    func store(secret: Data, callback: IosResultCallback) {
        remove()
        var cfError: Unmanaged<CFError>?
        guard let access = SecAccessControlCreateWithFlags(nil, kSecAttrAccessibleWhenPasscodeSetThisDeviceOnly, .biometryCurrentSet, &cfError) else {
            return callback.onResult(data: nil, token: nil, status: BridgeStatus.shared.FAILED)
        }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecAttrAccessControl as String: access,
            kSecValueData as String: secret,
        ]
        let status = SecItemAdd(query as CFDictionary, nil)
        if status == errSecSuccess {
            // Remember the enrolled set: a changed set means "invalidated", not "try again".
            let context = LAContext()
            var error: NSError?
            _ = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error)
            UserDefaults.standard.set(context.evaluatedPolicyDomainState, forKey: domainStateKey)
        }
        callback.onResult(data: nil, token: nil, status: status == errSecSuccess ? BridgeStatus.shared.OK : BridgeStatus.shared.FAILED)
    }

    func read(reason: String, cancelTitle: String, callback: IosResultCallback) {
        let context = LAContext()
        var error: NSError?
        guard context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error) else {
            return callback.onResult(data: nil, token: nil, status: BridgeStatus.shared.UNAVAILABLE)
        }
        if let saved = UserDefaults.standard.data(forKey: domainStateKey), saved != context.evaluatedPolicyDomainState {
            return callback.onResult(data: nil, token: nil, status: BridgeStatus.shared.INVALIDATED)
        }
        context.localizedReason = reason
        context.localizedCancelTitle = cancelTitle
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
            kSecUseAuthenticationContext as String: context,
        ]
        // SecItemCopyMatching blocks while Face ID is shown: never on the main thread.
        DispatchQueue.global(qos: .userInitiated).async {
            var item: CFTypeRef?
            let status = SecItemCopyMatching(query as CFDictionary, &item)
            let result: Int32
            switch status {
            case errSecSuccess: result = BridgeStatus.shared.OK
            case errSecUserCanceled: result = BridgeStatus.shared.CANCELLED
            case errSecItemNotFound: result = BridgeStatus.shared.INVALIDATED
            default: result = BridgeStatus.shared.FAILED // errSecAuthFailed, lockout: fall back to the password
            }
            let data = status == errSecSuccess ? item as? Data : nil
            DispatchQueue.main.async { callback.onResult(data: data, token: nil, status: result) }
        }
    }

    func remove() {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
        UserDefaults.standard.removeObject(forKey: domainStateKey)
    }
}
