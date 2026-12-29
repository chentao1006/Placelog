import Foundation
import SwiftData
import CoreLocation

@Model
final class Place {
    var placeID: UUID = UUID()
    var name: String = ""
    var latitude: Double = 0.0
    var longitude: Double = 0.0
    var radius: Float = 50.0
    var address: String?
    var isIgnored: Bool = false
    var isUserDefined: Bool = true
    var isPriority: Bool = false
    var category: String?
    
    var coordinate: CLLocationCoordinate2D {
        get { CLLocationCoordinate2D(latitude: latitude, longitude: longitude) }
        set {
            self.latitude = newValue.latitude
            self.longitude = newValue.longitude
        }
    }
    
    init(placeID: UUID = UUID(), 
         name: String, 
         coordinate: CLLocationCoordinate2D, 
         radius: Float = 50.0,
         address: String? = nil,
         isUserDefined: Bool = true,
         category: String? = nil) {
        self.placeID = placeID
        self.name = name
        self.latitude = coordinate.latitude
        self.longitude = coordinate.longitude
        self.radius = radius
        self.address = address
        self.isUserDefined = isUserDefined
        self.category = category
    }

    func convertToLite() -> PlaceLite {
        PlaceLite(
            placeID: placeID,
            name: name,
            latitude: latitude,
            longitude: longitude,
            radius: Int(radius),
            isIgnored: isIgnored,
            isUserDefined: isUserDefined,
            isPriority: isPriority,
            address: address,
            category: category
        )
    }
}

extension Place {
    static var homePredicate: Predicate<Place> {
        let names = AppLanguage.homePlaceNames
        return #Predicate<Place> { $0.isUserDefined && names.contains($0.name) }
    }

    static var otherImportantPlacesPredicate: Predicate<Place> {
        let names = AppLanguage.homePlaceNames
        return #Predicate<Place> { $0.isUserDefined && !names.contains($0.name) }
    }

    var isHome: Bool {
        isUserDefined && AppLanguage.homePlaceNames.contains(name)
    }

    var cloneKey: String {
        let normalizedName = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let normalizedAddress = (address ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let latitudeKey = Int((latitude * 100_000).rounded())
        let longitudeKey = Int((longitude * 100_000).rounded())
        let radiusKey = Int(radius.rounded())
        return "\(normalizedName)|\(normalizedAddress)|\(latitudeKey)|\(longitudeKey)|\(radiusKey)|\(isUserDefined)|\(isIgnored)|\(category ?? "")"
    }
}

// A machine-associated place can describe a nearby POI rather than the
// address recorded for this stay. Only user-defined places override it.
protocol FootprintPlaceCandidate {
    var placeID: UUID { get }
    var isUserDefined: Bool { get }
    var name: String { get }
    var address: String? { get }
}

extension Place: FootprintPlaceCandidate {}
extension PlaceLite: FootprintPlaceCandidate {}

extension FootprintPlaceCandidate {
    var footprintAliases: [String] {
        [name, address].compactMap { $0?.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
    }
}

private func resolveFootprintPlace<Candidate>(
    id: UUID?, address: String?,
    linked: (UUID) -> Candidate?, alias: (String) -> Candidate?
) -> Candidate? {
    if let id, let place = linked(id) { return place }
    guard let address = address?.trimmingCharacters(in: .whitespacesAndNewlines),
          !address.isEmpty else { return nil }
    return alias(address)
}

func matchedFootprintPlace(_ footprint: Footprint, places: [Place]) -> Place? {
    resolveFootprintPlace(
        id: footprint.placeID, address: footprint.address,
        linked: { id in places.first { $0.isUserDefined && $0.placeID == id } },
        alias: { address in places.first { $0.isUserDefined && $0.footprintAliases.contains(address) } }
    )
}

struct FootprintPlaceIndex<Candidate: FootprintPlaceCandidate> {
    private var linked: [UUID: Candidate] = [:]
    private var aliases: [String: Candidate] = [:]

    init(_ places: [Candidate]) {
        for place in places where place.isUserDefined {
            if linked[place.placeID] == nil { linked[place.placeID] = place }
            for alias in place.footprintAliases where aliases[alias] == nil { aliases[alias] = place }
        }
    }

    func match(id: UUID?, address: String?) -> Candidate? {
        resolveFootprintPlace(id: id, address: address, linked: { linked[$0] }, alias: { aliases[$0] })
    }
}
