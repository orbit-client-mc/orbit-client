//! `servers.dat`, the multiplayer list: uncompressed NBT, a root compound holding a `servers` list
//! of compounds.
//!
//! Entries are never decoded and re-encoded. The file is only walked to find where each one starts
//! and ends, so merging copies their bytes as they are. The input is untrusted: every length is
//! checked against what is left, and nesting is bounded.

use std::collections::HashSet;

pub const MAX_FILE_BYTES: u64 = 16 * 1024 * 1024;
const MAX_DEPTH: u32 = 32;
const MAX_SERVERS: usize = 10_000;
const DEFAULT_PORT_SUFFIX: &str = ":25565";
const LIST_NAME: &[u8] = b"servers";

const END: u8 = 0;
const BYTE: u8 = 1;
const SHORT: u8 = 2;
const INT: u8 = 3;
const LONG: u8 = 4;
const FLOAT: u8 = 5;
const DOUBLE: u8 = 6;
const BYTE_ARRAY: u8 = 7;
const STRING: u8 = 8;
const LIST: u8 = 9;
const COMPOUND: u8 = 10;
const INT_ARRAY: u8 = 11;

/// A list with nothing in it, to start from when the instance has no file yet.
const EMPTY: &[u8] = b"\x0A\x00\x00\x09\x00\x07servers\x0A\x00\x00\x00\x00\x00";

#[derive(Debug, Clone, Copy, PartialEq, Eq, thiserror::Error)]
#[error("not a server list the game can read")]
pub struct InvalidServers;

struct Entry<'a> {
    bytes: &'a [u8],
    /// Lower case and without the default port, to tell whether two entries are the same server.
    address: String,
    /// Recent game versions keep the last direct connection as a hidden entry.
    hidden: bool,
}

/// Where the list sits in the file, and its entries.
struct List<'a> {
    /// The offset of the element type, followed by the four bytes of the count.
    header: usize,
    end: usize,
    entries: Vec<Entry<'a>>,
}

struct Reader<'a> {
    data: &'a [u8],
    at: usize,
}

impl<'a> Reader<'a> {
    fn take(&mut self, count: usize) -> Result<&'a [u8], InvalidServers> {
        let end = self.at.checked_add(count).ok_or(InvalidServers)?;
        let bytes = self.data.get(self.at..end).ok_or(InvalidServers)?;
        self.at = end;
        Ok(bytes)
    }

    fn byte(&mut self) -> Result<u8, InvalidServers> {
        Ok(self.take(1)?[0])
    }

    fn string(&mut self) -> Result<&'a [u8], InvalidServers> {
        let length = self.take(2)?;
        self.take(usize::from(u16::from_be_bytes([length[0], length[1]])))
    }

    fn length(&mut self) -> Result<usize, InvalidServers> {
        let bytes: [u8; 4] = self.take(4)?.try_into().map_err(|_| InvalidServers)?;
        usize::try_from(i32::from_be_bytes(bytes)).map_err(|_| InvalidServers)
    }

    fn skip(&mut self, tag: u8, depth: u32) -> Result<(), InvalidServers> {
        if depth > MAX_DEPTH {
            return Err(InvalidServers);
        }
        let size = match tag {
            BYTE => 1,
            SHORT => 2,
            INT | FLOAT => 4,
            LONG | DOUBLE => 8,
            BYTE_ARRAY => self.length()?,
            INT_ARRAY => self.length()?.checked_mul(4).ok_or(InvalidServers)?,
            STRING => return self.string().map(drop),
            LIST => return self.skip_list(depth),
            COMPOUND => return self.skip_compound(depth),
            _ => return Err(InvalidServers),
        };
        self.take(size).map(drop)
    }

    fn skip_list(&mut self, depth: u32) -> Result<(), InvalidServers> {
        let element = self.byte()?;
        // A list of `End` takes no bytes per element, so any count but zero would spin here; `skip`
        // rejects it on the first one.
        for _ in 0..self.length()? {
            self.skip(element, depth + 1)?;
        }
        Ok(())
    }

    fn skip_compound(&mut self, depth: u32) -> Result<(), InvalidServers> {
        loop {
            let tag = self.byte()?;
            if tag == END {
                return Ok(());
            }
            self.string()?;
            self.skip(tag, depth + 1)?;
        }
    }

    fn entry(&mut self) -> Result<Entry<'a>, InvalidServers> {
        let start = self.at;
        let mut address = String::new();
        let mut hidden = false;
        loop {
            let tag = self.byte()?;
            if tag == END {
                break;
            }
            let name = self.string()?;
            if tag == STRING && name == b"ip" {
                address = normalize(self.string()?);
            } else if tag == BYTE && name == b"hidden" {
                hidden = self.byte()? != 0;
            } else {
                self.skip(tag, 2)?;
            }
        }
        Ok(Entry {
            bytes: &self.data[start..self.at],
            address,
            hidden,
        })
    }
}

fn normalize(address: &[u8]) -> String {
    let address = String::from_utf8_lossy(address).trim().to_ascii_lowercase();
    address
        .strip_suffix(DEFAULT_PORT_SUFFIX)
        .map(str::to_owned)
        .unwrap_or(address)
}

fn parse(data: &[u8]) -> Result<List<'_>, InvalidServers> {
    let mut reader = Reader { data, at: 0 };
    if reader.byte()? != COMPOUND {
        return Err(InvalidServers);
    }
    reader.string()?;
    let mut list = None;
    loop {
        let tag = reader.byte()?;
        if tag == END {
            break;
        }
        let name = reader.string()?;
        if tag != LIST || name != LIST_NAME {
            reader.skip(tag, 1)?;
            continue;
        }
        let header = reader.at;
        let element = reader.byte()?;
        let count = reader.length()?;
        if count > MAX_SERVERS || (count > 0 && element != COMPOUND) {
            return Err(InvalidServers);
        }
        let entries = (0..count)
            .map(|_| reader.entry())
            .collect::<Result<_, _>>()?;
        list = Some(List {
            header,
            end: reader.at,
            entries,
        });
    }
    list.ok_or(InvalidServers)
}

/// How many servers a player would see in the file.
pub fn count(data: &[u8]) -> Result<usize, InvalidServers> {
    Ok(parse(data)?
        .entries
        .iter()
        .filter(|entry| !entry.hidden && !entry.address.is_empty())
        .count())
}

#[derive(Debug)]
pub struct Merged {
    pub bytes: Vec<u8>,
    pub added: usize,
}

/// The instance's list followed by the source's servers it does not have yet.
pub fn merge(instance: Option<&[u8]>, source: &[u8]) -> Result<Merged, SourceOrInstance> {
    let instance_data = instance.unwrap_or(EMPTY);
    let target = parse(instance_data).map_err(|_| SourceOrInstance::Instance)?;
    let incoming = parse(source).map_err(|_| SourceOrInstance::Source)?;

    let mut known: HashSet<&str> = target
        .entries
        .iter()
        .map(|entry| entry.address.as_str())
        .collect();
    let new: Vec<&Entry> = incoming
        .entries
        .iter()
        .filter(|entry| !entry.hidden && !entry.address.is_empty())
        .filter(|entry| known.insert(entry.address.as_str()))
        .collect();

    let total = target.entries.len() + new.len();
    if total > MAX_SERVERS {
        return Err(SourceOrInstance::Source);
    }
    let total = i32::try_from(total).map_err(|_| SourceOrInstance::Source)?;

    let mut bytes = instance_data[..target.header].to_vec();
    bytes.push(COMPOUND);
    bytes.extend_from_slice(&total.to_be_bytes());
    bytes.extend_from_slice(&instance_data[target.header + 5..target.end]);
    for entry in &new {
        bytes.extend_from_slice(entry.bytes);
    }
    bytes.extend_from_slice(&instance_data[target.end..]);
    Ok(Merged {
        bytes,
        added: new.len(),
    })
}

/// Which of the two files could not be read.
#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub enum SourceOrInstance {
    Source,
    Instance,
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;

    fn string(value: &str) -> Vec<u8> {
        let mut bytes = u16::try_from(value.len()).unwrap().to_be_bytes().to_vec();
        bytes.extend_from_slice(value.as_bytes());
        bytes
    }

    fn server(address: &str, hidden: bool) -> Vec<u8> {
        let mut bytes = vec![STRING];
        bytes.extend(string("ip"));
        bytes.extend(string(address));
        bytes.push(STRING);
        bytes.extend(string("name"));
        bytes.extend(string("§aA name"));
        if hidden {
            bytes.push(BYTE);
            bytes.extend(string("hidden"));
            bytes.push(1);
        }
        bytes.push(END);
        bytes
    }

    fn file(entries: &[Vec<u8>]) -> Vec<u8> {
        let mut bytes = vec![COMPOUND, 0, 0, LIST];
        bytes.extend(string("servers"));
        bytes.push(if entries.is_empty() { END } else { COMPOUND });
        bytes.extend(i32::try_from(entries.len()).unwrap().to_be_bytes());
        entries.iter().for_each(|entry| bytes.extend(entry));
        bytes.push(END);
        bytes
    }

    /// A list with these addresses, for the tests of the modules that move whole files.
    pub(crate) fn list_of(addresses: &[&str]) -> Vec<u8> {
        file(
            &addresses
                .iter()
                .map(|address| server(address, false))
                .collect::<Vec<_>>(),
        )
    }

    #[test]
    fn counts_the_visible_servers() {
        let data = file(&[server("a.net", false), server("b.net", true)]);

        assert_eq!(count(&data), Ok(1));
    }

    #[test]
    fn adds_only_the_servers_the_instance_does_not_have() {
        let instance = list_of(&["a.net", "b.net"]);
        let source = list_of(&["B.NET:25565", "c.net", "c.net"]);

        let merged = merge(Some(&instance), &source).unwrap();

        assert_eq!(merged.added, 1);
        assert_eq!(merged.bytes, list_of(&["a.net", "b.net", "c.net"]));
    }

    #[test]
    fn a_different_port_is_a_different_server() {
        let merged = merge(Some(&list_of(&["a.net"])), &list_of(&["a.net:25566"])).unwrap();

        assert_eq!(merged.added, 1);
    }

    #[test]
    fn without_an_instance_file_the_source_servers_are_listed() {
        let merged = merge(None, &list_of(&["a.net"])).unwrap();

        assert_eq!(merged.bytes, list_of(&["a.net"]));
    }

    #[test]
    fn fills_an_empty_list_of_the_instance() {
        let merged = merge(Some(&file(&[])), &list_of(&["a.net"])).unwrap();

        assert_eq!(merged.bytes, list_of(&["a.net"]));
    }

    #[test]
    fn hidden_entries_are_not_imported() {
        let merged = merge(None, &file(&[server("secret.net", true)])).unwrap();

        assert_eq!(merged.added, 0);
    }

    #[test]
    fn says_which_file_is_broken() {
        let good = list_of(&["a.net"]);

        assert_eq!(
            merge(Some(b"junk"), &good).unwrap_err(),
            SourceOrInstance::Instance
        );
        assert_eq!(
            merge(Some(&good), b"junk").unwrap_err(),
            SourceOrInstance::Source
        );
    }

    #[test]
    fn rejects_every_truncation() {
        let data = list_of(&["a.net"]);

        for length in 0..data.len() {
            assert_eq!(count(&data[..length]), Err(InvalidServers), "{length}");
        }
    }

    #[test]
    fn rejects_a_huge_list_of_nothing_without_walking_it() {
        let mut data = vec![COMPOUND, 0, 0, LIST];
        data.extend(string("other"));
        data.push(END);
        data.extend(i32::MAX.to_be_bytes());
        data.push(END);

        assert_eq!(count(&data), Err(InvalidServers));
    }

    #[test]
    fn rejects_nesting_beyond_the_limit() {
        let mut data = vec![COMPOUND, 0, 0];
        for _ in 0..1000 {
            data.push(COMPOUND);
            data.extend(string("a"));
        }

        assert_eq!(count(&data), Err(InvalidServers));
    }
}
