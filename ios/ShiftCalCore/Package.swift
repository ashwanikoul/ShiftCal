// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "ShiftCalCore",
    platforms: [
        .iOS(.v17),
        .macOS(.v14)
    ],
    products: [
        .library(
            name: "ShiftCalCore",
            targets: ["ShiftCalCore"]
        )
    ],
    targets: [
        .target(
            name: "ShiftCalCore"
        ),
        .testTarget(
            name: "ShiftCalCoreTests",
            dependencies: ["ShiftCalCore"]
        )
    ]
)
