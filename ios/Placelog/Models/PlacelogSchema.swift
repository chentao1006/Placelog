import SwiftData

enum PlacelogSchemaV1: VersionedSchema {
    static var versionIdentifier = Schema.Version(1, 0, 0)

    static var models: [any PersistentModel.Type] {
        [
            Footprint.self,
            Place.self,
            TransportManualSelection.self,
            ActivityType.self,
            DailyInsight.self,
            TransportRecord.self
        ]
    }
}

enum PlacelogSchemaV2: VersionedSchema {
    static var versionIdentifier = Schema.Version(2, 0, 0)

    static var models: [any PersistentModel.Type] {
        [
            Footprint.self,
            Place.self,
            TransportManualSelection.self,
            ActivityType.self,
            DailyInsight.self,
            TransportRecord.self,
            // Legacy entity of the removed trip-plan feature; kept so existing
            // stores still match this schema. See FutureTrip.swift.
            FutureTrip.self
        ]
    }
}

enum PlacelogMigrationPlan: SchemaMigrationPlan {
    static var schemas: [any VersionedSchema.Type] {
        [PlacelogSchemaV1.self, PlacelogSchemaV2.self]
    }

    static var stages: [MigrationStage] {
        [
            .lightweight(fromVersion: PlacelogSchemaV1.self, toVersion: PlacelogSchemaV2.self)
        ]
    }
}
