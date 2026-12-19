import SwiftUI
import MapKit
import SwiftData
import UIKit

struct BoundaryLongPressDragArea: UIViewRepresentable {
    let minimumPressDuration: TimeInterval
    let onBegan: () -> Void
    let onChanged: (CGFloat) -> Void
    let onEnded: () -> Void
    
    func makeUIView(context: Context) -> UIView {
        let view = UIView()
        view.backgroundColor = .clear
        
        let recognizer = UILongPressGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.handleLongPress(_:)))
        recognizer.minimumPressDuration = minimumPressDuration
        recognizer.allowableMovement = 12
        recognizer.cancelsTouchesInView = false
        recognizer.delegate = context.coordinator
        view.addGestureRecognizer(recognizer)
        
        return view
    }
    
    func updateUIView(_ uiView: UIView, context: Context) {
        context.coordinator.parent = self
    }
    
    func makeCoordinator() -> Coordinator {
        Coordinator(parent: self)
    }
    
    static func dismantleUIView(_ uiView: UIView, coordinator: Coordinator) {
        coordinator.parent.onEnded()
    }
    
    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        var parent: BoundaryLongPressDragArea
        private var startLocation: CGPoint = .zero
        
        init(parent: BoundaryLongPressDragArea) {
            self.parent = parent
        }
        
        @objc func handleLongPress(_ recognizer: UILongPressGestureRecognizer) {
            let location = recognizer.location(in: recognizer.view?.window)
            
            switch recognizer.state {
            case .began:
                startLocation = location
                parent.onBegan()
            case .changed:
                parent.onChanged(location.y - startLocation.y)
            case .ended, .cancelled, .failed:
                parent.onEnded()
            default:
                break
            }
        }
        
        func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
            true
        }
    }
}

// A custom scroll view that allows precise, continuous two-way programmatic scrolling
struct ControllableScrollView<Content: View>: UIViewRepresentable {
    @Binding var contentOffset: CGFloat
    var updateIdentifier: Int
    var viewportHeight: CGFloat
    var isScrollEnabled: Bool
    var content: () -> Content
    
    func makeUIView(context: Context) -> UIScrollView {
        let scrollView = UIScrollView()
        scrollView.delegate = context.coordinator
        scrollView.showsVerticalScrollIndicator = false
        scrollView.backgroundColor = UIColor.systemGray6 // 左侧无卡片的背景用灰色
        scrollView.contentInsetAdjustmentBehavior = .never
        scrollView.alwaysBounceVertical = true
        scrollView.isScrollEnabled = isScrollEnabled
        
        let host = UIHostingController(rootView: content())
        host.view.backgroundColor = .clear
        host.view.translatesAutoresizingMaskIntoConstraints = false
        scrollView.addSubview(host.view)
        
        NSLayoutConstraint.activate([
            host.view.topAnchor.constraint(equalTo: scrollView.contentLayoutGuide.topAnchor),
            host.view.bottomAnchor.constraint(equalTo: scrollView.contentLayoutGuide.bottomAnchor),
            host.view.leadingAnchor.constraint(equalTo: scrollView.contentLayoutGuide.leadingAnchor),
            host.view.trailingAnchor.constraint(equalTo: scrollView.contentLayoutGuide.trailingAnchor),
            host.view.widthAnchor.constraint(equalTo: scrollView.frameLayoutGuide.widthAnchor)
        ])
        
        context.coordinator.hostingController = host
        context.coordinator.lastUpdateIdentifier = updateIdentifier
        return scrollView
    }
    
    func updateUIView(_ uiView: UIScrollView, context: Context) {
        if uiView.isScrollEnabled != isScrollEnabled {
            uiView.isScrollEnabled = isScrollEnabled
        }
        
        if context.coordinator.lastUpdateIdentifier != updateIdentifier || context.coordinator.lastViewportHeight != viewportHeight {
            context.coordinator.hostingController?.rootView = content()
            context.coordinator.lastUpdateIdentifier = updateIdentifier
            context.coordinator.lastViewportHeight = viewportHeight
            context.coordinator.hostingController?.view.setNeedsLayout()
        }
        
        // Prevent recursive updates by checking if we are actively dragging
        if abs(uiView.contentOffset.y - contentOffset) > 1.0 && !uiView.isDragging && !uiView.isDecelerating {
            let maxOffset = max(0, uiView.contentSize.height - uiView.bounds.height)
            let safeOffset = min(max(0, contentOffset), maxOffset)
            uiView.setContentOffset(CGPoint(x: 0, y: safeOffset), animated: false)
        }
    }
    
    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }
    
    class Coordinator: NSObject, UIScrollViewDelegate {
        var parent: ControllableScrollView
        var hostingController: UIHostingController<Content>?
        var lastUpdateIdentifier: Int = 0
        var lastViewportHeight: CGFloat = -1
        
        init(_ parent: ControllableScrollView) {
            self.parent = parent
        }
        
        func scrollViewDidScroll(_ scrollView: UIScrollView) {
            if scrollView.isDragging || scrollView.isDecelerating {
                DispatchQueue.main.async {
                    self.parent.contentOffset = scrollView.contentOffset.y
                }
            }
        }
    }
}
