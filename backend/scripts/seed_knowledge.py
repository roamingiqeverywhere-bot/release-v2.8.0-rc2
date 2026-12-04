import json
from datetime import datetime, timezone
from backend.app.core.db import init_db
from backend.app.services.knowledge_service import upsert_document

DESTINATION_DOCUMENTS = [
    {
        "id": "dest_goa_01",
        "title": "Goa Coastal Beaches & Heritage Guide",
        "content": "Goa is renowned for its golden coastline, Portuguese colonial architecture, and lively culture. North Goa (Baga, Anjuna, Calangute, Vagator) offers vibrant beach shacks, water sports, and Saturday night markets. South Goa (Palolem, Agonda, Benaulim, Majorda) features serene secluded bays, luxury resorts, and quiet fishing villages. Key heritage sites include the UNESCO Basilica of Bom Jesus and Se Cathedral in Old Goa. The regional cuisine features fish curry thali, prawn balchao, poi bread, and feni.",
        "source_url": "https://www.goatourism.gov.in/",
        "source_type": "official_tourism",
        "region": "West India",
        "tags": ["goa", "beaches", "heritage", "nightlife", "seafood", "water sports"],
        "verified_at": "2026-10-25T00:00:00Z",
        "expires_at": None
    },
    {
        "id": "dest_gokarna_01",
        "title": "Gokarna Spiritual Heritage & Cliff Trek Guide",
        "content": "Gokarna is a peaceful coastal temple town in Karnataka known for the 4th-century Mahabaleshwar Temple enshrining the Atmalinga. The famous five-beach trek connects Gokarna Main Beach, Kudle Beach, Om Beach, Half Moon Beach, and Paradise Beach along picturesque laterite sea cliffs. The town is popular with backpackers, yoga practitioners, and solo travelers. Famous foods include Neer Dosa, banana buns, seafood thalis, and filter coffee. Best visited between October and March.",
        "source_url": "https://karnatakatourism.org/destination/gokarna/",
        "source_type": "official_tourism",
        "region": "South India",
        "tags": ["gokarna", "beaches", "temple", "trekking", "hostels", "karnataka"],
        "verified_at": "2026-10-26T00:00:00Z",
        "expires_at": None
    },
    {
        "id": "dest_hampi_01",
        "title": "Hampi UNESCO World Heritage & Vijayanagara Ruins",
        "content": "Hampi, situated along the Tungabhadra River in Karnataka, was the flourishing 14th-century capital of the Vijayanagara Empire. The landscape is characterized by thousands of ancient stone monuments set amid ochre-colored boulder hills. Highlights include the Virupaksha Temple, the stone chariot at Vijaya Vittala Temple, Lotus Mahal, Elephant Stables, and Queen's Bath. Across the river, Hippie Island (Anegundi) offers relaxed guesthouses, cliff jumping at Sanapur Lake, and sunrise points like Anjanadri Hill.",
        "source_url": "https://whc.unesco.org/en/list/241/",
        "source_type": "unesco_official",
        "region": "South India",
        "tags": ["hampi", "unesco", "heritage", "ruins", "bouldering", "history"],
        "verified_at": "2026-10-20T00:00:00Z",
        "expires_at": None
    },
    {
        "id": "dest_manali_01",
        "title": "Manali Adventure & High Himalayan Valleys",
        "content": "Manali sits at 2,050 meters altitude in Himachal Pradesh's Beas River Valley. Old Manali features traditional wooden-and-stone Kathkuni houses, apple orchards, and cozy bohemian bakeries. Key attractions include Hadimba Devi Temple, Vashisht Hot Sulphur Springs, and Solang Valley for paragliding, zorbing, and skiing. Atal Tunnel connects Manali to the high-altitude desert of Lahaul and Spiti. Famous local cuisine includes Siddu, trout fish, Dham, and rhododendron juice.",
        "source_url": "https://himachaltourism.gov.in/",
        "source_type": "official_tourism",
        "region": "North India",
        "tags": ["manali", "mountains", "snow", "adventure", "himachal", "trekking"],
        "verified_at": "2026-10-22T00:00:00Z",
        "expires_at": None
    },
    {
        "id": "dest_kashmir_01",
        "title": "Kashmir Valley Lakes, Meadows & Alpine Wonderland",
        "content": "Kashmir Valley is renowned for Dal Lake's floating shikaras and wooden houseboats in Srinagar, Mughal Gardens (Shalimar, Nishat, Chashme Shahi), Gulmarg's high-altitude cable car (Gondola), and Pahalgam's Betaab Valley. The culinary culture features the ceremonial multi-course Wazwan, Rogan Josh, Modur Pulao, Kahwa green tea, and Noon Chai. Best seasons are April to October for lush valleys and December to February for snow sports.",
        "source_url": "https://jktourism.jk.gov.in/",
        "source_type": "official_tourism",
        "region": "North India",
        "tags": ["kashmir", "srinagar", "dal lake", "gulmarg", "pahalgam", "wazwan"],
        "verified_at": "2026-10-24T00:00:00Z",
        "expires_at": None
    }
]

def seed():
    init_db()
    for doc in DESTINATION_DOCUMENTS:
        doc_id = upsert_document(doc)
        print(f"Seeded knowledge document: {doc_id} - {doc['title']}")
    print(f"Total {len(DESTINATION_DOCUMENTS)} destination knowledge documents seeded successfully.")

if __name__ == "__main__":
    seed()
