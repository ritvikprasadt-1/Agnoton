# 0004 Encrypt the foundation state on the device

The first app slice stores settings, the cached device session and a small chat history in typed DataStore. Android Keystore holds the non-exportable AES key. DataStore writes authenticated AES-GCM ciphertext and reports an unreadable file without clearing it. The first release allows 12 chats and 16 messages per chat. It shows a capacity message and preserves existing history at either limit. Indexed search and Room remain part of the memory phase. History uses a dedicated tab so it is reachable with one hand on a phone.
