import GoogleSignIn
import SwiftUI
import SharedApp

@main
struct CMPTemplateApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeRoot()
                .ignoresSafeArea()
                .onOpenURL { url in _ = GIDSignIn.sharedInstance.handle(url) }
        }
    }
}

struct ComposeRoot: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(backup: IosBackupBridges(
            crypto: BackupCryptoBridge(), vault: BiometricVaultBridge(), auth: GoogleDriveAuthBridge()))
    }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
