//! Offline generation shared by the desktop map and survey comparison.
pub mod sites;
pub mod survey;
pub mod terrain;

// Keep the development target independent of the last measured generator.
pub const PACK_TARGET: &str = "1.6.1";
pub const PROFILE_VERSION: &str = "1.6.0";
