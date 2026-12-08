import Foundation
import GoogleSignIn
import SharedApp
import UIKit

/// GoogleSignIn-iOS, scope drive.appdata only. The client id comes from Info.plist (GIDClientID); the reversed
/// client id is a URL scheme, and the App passes callback URLs to GIDSignIn.sharedInstance.handle(_:).
/// GoogleSignIn also asks for basic profile (openid, email, profile); the app does not read, store or send it.
final class GoogleDriveAuthBridge: NSObject, IosGoogleAuthBridge {
    func accessToken(scope: String, interactive: Bool, callback: IosResultCallback) {
        DispatchQueue.main.async {
            let signIn = GIDSignIn.sharedInstance
            if let user = signIn.currentUser {
                self.ensureScope(user, scope, interactive, callback)
            } else if signIn.hasPreviousSignIn() {
                signIn.restorePreviousSignIn { user, _ in
                    if let user { self.ensureScope(user, scope, interactive, callback) }
                    else { self.interactiveSignIn(scope, interactive, callback) }
                }
            } else {
                self.interactiveSignIn(scope, interactive, callback)
            }
        }
    }

    func signOut() {
        DispatchQueue.main.async { GIDSignIn.sharedInstance.signOut() }
    }

    private func interactiveSignIn(_ scope: String, _ interactive: Bool, _ callback: IosResultCallback) {
        guard interactive, let vc = Self.topViewController() else { return Self.reply(callback, nil, BridgeStatus.shared.NEEDS_USER) }
        GIDSignIn.sharedInstance.signIn(withPresenting: vc, hint: nil, additionalScopes: [scope]) { result, error in
            if let user = result?.user { self.ensureScope(user, scope, false, callback) }
            else { Self.reply(callback, nil, Self.status(of: error)) }
        }
    }

    private func ensureScope(_ user: GIDGoogleUser, _ scope: String, _ interactive: Bool, _ callback: IosResultCallback) {
        if user.grantedScopes?.contains(scope) == true {
            user.refreshTokensIfNeeded { user, error in
                Self.reply(callback, user?.accessToken.tokenString, user == nil ? Self.status(of: error) : BridgeStatus.shared.OK)
            }
            return
        }
        guard interactive, let vc = Self.topViewController() else { return Self.reply(callback, nil, BridgeStatus.shared.NEEDS_USER) }
        user.addScopes([scope], presenting: vc) { result, error in
            guard let user = result?.user, user.grantedScopes?.contains(scope) == true else {
                return Self.reply(callback, nil, Self.status(of: error))
            }
            Self.reply(callback, user.accessToken.tokenString, BridgeStatus.shared.OK)
        }
    }

    private static func status(of error: Error?) -> Int32 {
        guard let error = error as NSError? else { return BridgeStatus.shared.FAILED }
        return error.domain == kGIDSignInErrorDomain && error.code == GIDSignInError.canceled.rawValue
            ? BridgeStatus.shared.CANCELLED : BridgeStatus.shared.FAILED
    }

    private static func reply(_ callback: IosResultCallback, _ token: String?, _ status: Int32) {
        DispatchQueue.main.async { callback.onResult(data: nil, token: token, status: status) }
    }

    private static func topViewController() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first { $0.activationState == .foregroundActive }
        var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }
}
