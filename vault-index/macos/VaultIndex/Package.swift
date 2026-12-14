// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "VaultIndex",
    platforms: [.macOS(.v13)],
    dependencies: [
        .package(url: "https://github.com/tylerjonesio/vlckit-spm.git", from: "3.6.0")
    ],
    targets: [
        .executableTarget(
            name: "VaultIndex",
            dependencies: [
                .product(name: "VLCKitSPM", package: "vlckit-spm")
            ],
            path: "Sources/VaultIndex",
            resources: [
                .process("Resources")
            ],
            linkerSettings: [
                .linkedFramework("AVKit")
            ]
        )
    ]
)
