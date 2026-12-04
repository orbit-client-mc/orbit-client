//! Installing and starting a version straight from Mojang's metadata: rules, verified downloads into
//! a cache every instance shares, and the command line the version's JSON describes.

pub mod command;
pub mod fetch;
pub mod install;
pub mod meta;
pub mod natives;
pub mod rules;
